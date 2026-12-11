package com.smartcare.service;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.AuditEntry;
import com.smartcare.model.PasswordHash;
import com.smartcare.model.Role;
import com.smartcare.model.UserAccount;
import com.smartcare.repository.AuditLogRepository;
import com.smartcare.repository.SettingsRepository;
import com.smartcare.repository.UserRepository;
import com.smartcare.util.PasswordHasher;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Signs users in and out against the MySQL {@code users} table.
 *
 * <ul>
 *   <li>Passwords are verified against per-user PBKDF2-HMAC-SHA256 hashes ({@link PasswordHasher}).</li>
 *   <li>The selected account type (Admin / Patient) must match the account's role.</li>
 *   <li>After {@code max_failed_logins} wrong passwords (default 5) the account is locked for
 *       {@code lockout_minutes} (default 15); both values live in {@code system_settings}.</li>
 *   <li>Accounts flagged {@code must_change_password} (the initial accounts) can only change
 *       their password until they do so; staff operations stay blocked meanwhile.</li>
 *   <li>Old hashes (fewer iterations) are upgraded after a successful sign-in.</li>
 *   <li>Successful and failed sign-ins, lockouts, password changes and sign-outs are audited.</li>
 * </ul>
 */
public class AuthenticationService {

    /** Outcome of a sign-in attempt. */
    public enum LoginStatus {
        /** Signed in. */
        SUCCESS,
        /** Signed in, but the password must be changed before anything else. */
        PASSWORD_CHANGE_REQUIRED,
        /** Unknown user, wrong password, wrong account type or disabled account (not told apart). */
        INVALID_CREDENTIALS,
        /** Too many failed attempts; try again later. */
        LOCKED,
        /** The account database could not be reached. */
        UNAVAILABLE
    }

    /** Result of {@link #authenticate}. */
    public record LoginResult(LoginStatus status, String message) {
        public boolean signedIn() {
            return status == LoginStatus.SUCCESS || status == LoginStatus.PASSWORD_CHANGE_REQUIRED;
        }
    }

    static final int DEFAULT_MAX_FAILED = 5;
    static final int DEFAULT_LOCKOUT_MINUTES = 15;

    private final SessionManager session;
    private final UserRepository users;
    private final SettingsRepository settings;
    private final AuditLogRepository auditLog;
    private final PasswordHasher hasher;

    public AuthenticationService(SessionManager session, UserRepository users, SettingsRepository settings,
                                 AuditLogRepository auditLog, PasswordHasher hasher) {
        this.session = Objects.requireNonNull(session);
        this.users = Objects.requireNonNull(users);
        this.settings = Objects.requireNonNull(settings);
        this.auditLog = Objects.requireNonNull(auditLog);
        this.hasher = Objects.requireNonNull(hasher);
    }

    /**
     * Checks the credentials for the selected account type and, on success, starts a session
     * with that role. The password array is not cleared here; the caller owns it.
     *
     * @param admin    true for the Admin account type, false for the Patient account type
     * @param username entered username (case-insensitive, surrounding spaces ignored)
     */
    public LoginResult authenticate(boolean admin, String username, char[] password) {
        if (username == null || username.isBlank() || password == null || password.length == 0) {
            return invalid();
        }
        String name = username.trim();
        Role wanted = admin ? Role.ADMIN : Role.PATIENT;
        Optional<UserAccount> found;
        try {
            found = users.findByUsername(name);
        } catch (DataAccessException ex) {
            return new LoginResult(LoginStatus.UNAVAILABLE, "Sign-in is unavailable: " + ex.getMessage());
        }
        if (found.isEmpty()) {
            hasher.verifyDummy(password); // same work as a real check, so timing does not reveal valid usernames
            record(entry(null, "LOGIN_FAILED", null, "unknown username '" + name + "'"));
            return invalid();
        }
        UserAccount user = found.get();
        LocalDateTime now = LocalDateTime.now();
        if (user.isLocked(now)) {
            record(entry(user, "LOGIN_BLOCKED", String.valueOf(user.id()),
                    user.username() + " is locked until " + user.lockedUntil().withNano(0)));
            return new LoginResult(LoginStatus.LOCKED, "This account is locked after too many failed attempts. Try again after "
                    + user.lockedUntil().toLocalTime().withNano(0) + ".");
        }
        boolean passwordOk = hasher.verify(password, user.passwordHash());
        if (!passwordOk) {
            return recordFailure(user, now);
        }
        if (!user.active() || user.role() != wanted) {
            record(entry(user, "LOGIN_FAILED", String.valueOf(user.id()), user.username()
                    + (user.active() ? " used the " + wanted + " sign-in" : " is disabled")));
            return invalid();
        }
        try {
            users.recordSuccessfulLogin(user.id(), now,
                    entry(user, "LOGIN", String.valueOf(user.id()), "signed in as " + user.role()));
            if (hasher.needsRehash(user.passwordHash())) {
                users.updatePassword(user.id(), hasher.hash(password), user.mustChangePassword(),
                        entry(user, "PASSWORD_REHASH", String.valueOf(user.id()),
                                "hash upgraded to " + hasher.getIterations() + " iterations"));
            }
        } catch (DataAccessException ex) {
            return new LoginResult(LoginStatus.UNAVAILABLE, "Sign-in is unavailable: " + ex.getMessage());
        }
        session.setSession(user.role(), user.patientId(), user.id(), user.username(), user.mustChangePassword());
        return user.mustChangePassword()
                ? new LoginResult(LoginStatus.PASSWORD_CHANGE_REQUIRED, "Please choose a new password before continuing.")
                : new LoginResult(LoginStatus.SUCCESS, "Welcome, " + user.fullName() + ".");
    }

    /** Compatibility wrapper: true when the user is signed in (including "password change required"). */
    public boolean login(boolean admin, String username, char[] password) {
        return authenticate(admin, username, password).signedIn();
    }

    /**
     * Changes the signed-in user's password after checking the current one.
     *
     * @return null on success, otherwise the reason it was refused
     */
    public String changePassword(char[] currentPassword, char[] newPassword) {
        Integer userId = session.getUserId();
        if (userId == null) {
            return "No user is signed in.";
        }
        try {
            Optional<UserAccount> found = users.findById(userId);
            if (found.isEmpty()) {
                return "The account no longer exists.";
            }
            UserAccount user = found.get();
            if (!hasher.verify(currentPassword, user.passwordHash())) {
                return "The current password is not correct.";
            }
            String policy = PasswordHasher.policyViolation(user.username(), newPassword);
            if (policy != null) {
                return policy;
            }
            if (hasher.verify(newPassword, user.passwordHash())) {
                return "The new password must be different from the current one.";
            }
            PasswordHash hash = hasher.hash(newPassword);
            users.updatePassword(user.id(), hash, false,
                    session.audit("PASSWORD_CHANGE", "user", String.valueOf(user.id()), user.username() + " changed the password"));
            session.passwordChanged();
            return null;
        } catch (DataAccessException ex) {
            return "The password was not changed: " + ex.getMessage();
        }
    }

    /** Ends the current session. */
    public void logout() {
        if (session.getUserId() != null) {
            record(session.audit("LOGOUT", "user", String.valueOf(session.getUserId()), session.getUsername() + " signed out"));
        }
        session.clear();
    }

    private LoginResult recordFailure(UserAccount user, LocalDateTime now) {
        int max = Math.max(1, settings.getInt("max_failed_logins", DEFAULT_MAX_FAILED));
        int minutes = Math.max(1, settings.getInt("lockout_minutes", DEFAULT_LOCKOUT_MINUTES));
        int attempts = user.failedAttempts() + 1;
        LocalDateTime lockUntil = null;
        String action = "LOGIN_FAILED";
        if (attempts >= max) {
            lockUntil = now.plusMinutes(minutes);
            attempts = 0;
            action = "ACCOUNT_LOCKED";
        }
        try {
            users.recordFailedLogin(user.id(), attempts, lockUntil,
                    entry(user, action, String.valueOf(user.id()),
                            "wrong password for " + user.username() + (lockUntil == null ? "" : "; locked until " + lockUntil.withNano(0))));
        } catch (DataAccessException ex) {
            System.err.println("Could not record failed sign-in: " + ex.getMessage());
        }
        if (lockUntil != null) {
            return new LoginResult(LoginStatus.LOCKED, "Too many failed attempts. The account is locked for "
                    + minutes + " minutes.");
        }
        return invalid();
    }

    /** Audit entry for a sign-in event (the session is not started yet, so the account is named explicitly). */
    private static AuditEntry entry(UserAccount user, String action, String entityId, String details) {
        return new AuditEntry(null, LocalDateTime.now(),
                user == null ? null : user.id(),
                user == null ? null : user.username(),
                user == null ? "GUEST" : user.role().name(),
                action, "user", entityId, details);
    }

    private void record(AuditEntry e) {
        try {
            auditLog.record(e);
        } catch (DataAccessException ex) {
            System.err.println("Could not write audit log: " + ex.getMessage());
        }
    }

    private static LoginResult invalid() {
        return new LoginResult(LoginStatus.INVALID_CREDENTIALS, "Invalid username or password for the selected account.");
    }
}
