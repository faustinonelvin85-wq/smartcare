package com.smartcare.service;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Role;
import com.smartcare.model.UserAccount;
import com.smartcare.repository.UserRepository;
import com.smartcare.util.PasswordHasher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * User-account management for administrators: list, create, edit name/role/active flag,
 * reset password and unlock. Every change is audited in the same transaction.
 *
 * <p>Safety rules: an administrator cannot disable or demote their own account, and the last
 * active administrator cannot be disabled or demoted, so the system can never be left without
 * an administrator.</p>
 */
public class UserService {

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._-]{3,50}");

    private final SessionManager session;
    private final UserRepository users;
    private final PasswordHasher hasher;

    public UserService(SessionManager session, UserRepository users, PasswordHasher hasher) {
        this.session = Objects.requireNonNull(session);
        this.users = Objects.requireNonNull(users);
        this.hasher = Objects.requireNonNull(hasher);
    }

    /** All accounts without password data (admin only). */
    public List<UserAccount> listUsers() {
        if (!session.isAdmin()) {
            return Collections.emptyList();
        }
        try {
            List<UserAccount> out = new ArrayList<>();
            for (UserAccount u : users.findAll()) {
                out.add(u.withoutCredentials());
            }
            return out;
        } catch (DataAccessException ex) {
            System.err.println("Could not list users: " + ex.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Creates an account with a temporary password that must be changed at first sign-in.
     */
    public OperationResult createUser(String username, String fullName, Role role, char[] temporaryPassword) {
        if (!session.isAdmin()) {
            return OperationResult.fail("Only administrators can create accounts.");
        }
        if (username == null || !USERNAME.matcher(username.trim()).matches()) {
            return OperationResult.fail("Username: 3-50 letters, digits, dot, underscore or hyphen.");
        }
        if (fullName == null || fullName.isBlank() || fullName.trim().length() > 100) {
            return OperationResult.fail("Enter the full name (up to 100 characters).");
        }
        if (role != Role.ADMIN && role != Role.PATIENT) {
            return OperationResult.fail("Choose the ADMIN or PATIENT role.");
        }
        String policy = PasswordHasher.policyViolation(username, temporaryPassword);
        if (policy != null) {
            return OperationResult.fail("Temporary password: " + policy);
        }
        String name = username.trim();
        try {
            if (users.findByUsername(name).isPresent()) {
                return OperationResult.fail("The username '" + name + "' is already taken.");
            }
            UserAccount created = users.insert(new UserAccount(null, name, fullName.trim(), role, true, true,
                            0, null, null, null, hasher.hash(temporaryPassword)),
                    session.audit("CREATE_USER", "user", null, name + " (" + role + ") created; password change required"));
            return OperationResult.ok("Account '" + created.username() + "' created. The user must change the "
                    + "temporary password at first sign-in.");
        } catch (DataAccessException ex) {
            return OperationResult.fail("The account was not created: " + ex.getMessage());
        }
    }

    /** Changes the full name, role and active flag of an account. */
    public OperationResult updateUser(int userId, String fullName, Role role, boolean active) {
        if (!session.isAdmin()) {
            return OperationResult.fail("Only administrators can edit accounts.");
        }
        if (fullName == null || fullName.isBlank() || fullName.trim().length() > 100) {
            return OperationResult.fail("Enter the full name (up to 100 characters).");
        }
        if (role != Role.ADMIN && role != Role.PATIENT) {
            return OperationResult.fail("Choose the ADMIN or PATIENT role.");
        }
        try {
            Optional<UserAccount> found = users.findById(userId);
            if (found.isEmpty()) {
                return OperationResult.fail("The account no longer exists.");
            }
            UserAccount u = found.get();
            boolean losesAdmin = u.role() == Role.ADMIN && u.active() && (role != Role.ADMIN || !active);
            if (losesAdmin && Objects.equals(session.getUserId(), u.id())) {
                return OperationResult.fail("You cannot disable or demote your own account.");
            }
            if (losesAdmin && users.countActiveAdmins() <= 1) {
                return OperationResult.fail("This is the last active administrator; create another administrator first.");
            }
            String details = describe(u, fullName.trim(), role, active);
            if (details.isEmpty()) {
                return OperationResult.ok("No changes to save.");
            }
            users.updateProfile(new UserAccount(u.id(), u.username(), fullName.trim(), role, active,
                    u.mustChangePassword(), u.failedAttempts(), u.lockedUntil(), u.lastLoginAt(), u.patientId(), null),
                    session.audit("UPDATE_USER", "user", String.valueOf(u.id()), u.username() + ": " + details));
            return OperationResult.ok("Account '" + u.username() + "' updated.");
        } catch (DataAccessException ex) {
            return OperationResult.fail("The account was not updated: " + ex.getMessage());
        }
    }

    /** Sets a new temporary password (must be changed at next sign-in) and unlocks the account. */
    public OperationResult resetPassword(int userId, char[] temporaryPassword) {
        if (!session.isAdmin()) {
            return OperationResult.fail("Only administrators can reset passwords.");
        }
        try {
            Optional<UserAccount> found = users.findById(userId);
            if (found.isEmpty()) {
                return OperationResult.fail("The account no longer exists.");
            }
            UserAccount u = found.get();
            String policy = PasswordHasher.policyViolation(u.username(), temporaryPassword);
            if (policy != null) {
                return OperationResult.fail("Temporary password: " + policy);
            }
            users.updatePassword(u.id(), hasher.hash(temporaryPassword), true,
                    session.audit("RESET_PASSWORD", "user", String.valueOf(u.id()),
                            u.username() + ": temporary password set, change required, lock cleared"));
            return OperationResult.ok("Temporary password set for '" + u.username() + "'.");
        } catch (DataAccessException ex) {
            return OperationResult.fail("The password was not reset: " + ex.getMessage());
        }
    }

    /** Clears a lockout without changing the password. */
    public OperationResult unlock(int userId) {
        if (!session.isAdmin()) {
            return OperationResult.fail("Only administrators can unlock accounts.");
        }
        try {
            Optional<UserAccount> found = users.findById(userId);
            if (found.isEmpty()) {
                return OperationResult.fail("The account no longer exists.");
            }
            UserAccount u = found.get();
            users.recordFailedLogin(u.id(), 0, null,
                    session.audit("UNLOCK_USER", "user", String.valueOf(u.id()), u.username() + " unlocked"));
            return OperationResult.ok("Account '" + u.username() + "' unlocked.");
        } catch (DataAccessException ex) {
            return OperationResult.fail("The account was not unlocked: " + ex.getMessage());
        }
    }

    private static String describe(UserAccount u, String fullName, Role role, boolean active) {
        List<String> parts = new ArrayList<>();
        if (!u.fullName().equals(fullName)) {
            parts.add("name '" + u.fullName() + "' -> '" + fullName + "'");
        }
        if (u.role() != role) {
            parts.add("role " + u.role() + " -> " + role);
        }
        if (u.active() != active) {
            parts.add(active ? "enabled" : "disabled");
        }
        return String.join("; ", parts);
    }
}
