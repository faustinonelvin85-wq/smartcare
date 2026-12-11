package com.smartcare.service;

import com.smartcare.model.AuditEntry;
import com.smartcare.model.Role;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Holds the current session: role, signed-in account (id and username) and, for verified
 * patients, their patient ID. Every service consults it to enforce role-based access, and
 * {@link #audit} stamps audit-log entries with the current user.
 */
public class SessionManager {

    private Role role = Role.GUEST;
    private String authenticatedPatientId;
    private Integer userId;
    private String username;
    private boolean passwordChangeRequired;

    /** Starts a session with the given role; {@code patientId} may be null. No account is attached. */
    public synchronized void setSession(Role role, String patientId) {
        setSession(role, patientId, null, null, false);
    }

    /** Starts a session for a signed-in account. */
    public synchronized void setSession(Role role, String patientId, Integer userId, String username,
                                        boolean passwordChangeRequired) {
        this.role = Objects.requireNonNull(role);
        this.authenticatedPatientId = patientId;
        this.userId = userId;
        this.username = username;
        this.passwordChangeRequired = passwordChangeRequired;
    }

    /** Ends the session and returns to the GUEST role. */
    public synchronized void clear() {
        setSession(Role.GUEST, null, null, null, false);
    }

    public synchronized Role getRole() {
        return role;
    }

    public synchronized String getAuthenticatedPatientId() {
        return authenticatedPatientId;
    }

    /** Signed-in account id, or null. */
    public synchronized Integer getUserId() {
        return userId;
    }

    /** Signed-in username, or null. */
    public synchronized String getUsername() {
        return username;
    }

    /** True while the signed-in user still has to replace an initial or temporary password. */
    public synchronized boolean isPasswordChangeRequired() {
        return passwordChangeRequired;
    }

    synchronized void passwordChanged() {
        passwordChangeRequired = false;
    }

    /**
     * True when the current session is a staff (admin) session. A session whose initial password
     * has not been changed yet does not count, so no staff operation can run before the change.
     */
    public synchronized boolean isAdmin() {
        return role == Role.ADMIN && !passwordChangeRequired;
    }

    /** Builds an audit entry for the current user. */
    public synchronized AuditEntry audit(String action, String entityType, String entityId, String details) {
        return new AuditEntry(null, LocalDateTime.now(), userId, username, role.name(),
                action, entityType, entityId, details);
    }
}
