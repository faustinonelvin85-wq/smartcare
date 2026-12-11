package com.smartcare.model;

import java.time.LocalDateTime;

/**
 * A login account (table {@code users}).
 *
 * @param id                 database id (null before it is stored)
 * @param username           unique login name
 * @param fullName           display name
 * @param role               ADMIN or PATIENT
 * @param active             false when the account is disabled
 * @param mustChangePassword true until the user replaces an initial/temporary password
 * @param failedAttempts     consecutive failed sign-ins
 * @param lockedUntil        sign-in blocked until this time (null when not locked)
 * @param lastLoginAt        last successful sign-in (may be null)
 * @param patientId          linked patient record for PATIENT accounts (may be null)
 * @param passwordHash       password verifier; null in copies handed to the UI
 */
public record UserAccount(
        Integer id,
        String username,
        String fullName,
        Role role,
        boolean active,
        boolean mustChangePassword,
        int failedAttempts,
        LocalDateTime lockedUntil,
        LocalDateTime lastLoginAt,
        String patientId,
        PasswordHash passwordHash) {

    /** True when sign-in is currently blocked by the lockout rule. */
    public boolean isLocked(LocalDateTime now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    /** Copy without the password verifier (for lists shown in the UI). */
    public UserAccount withoutCredentials() {
        return new UserAccount(id, username, fullName, role, active, mustChangePassword, failedAttempts,
                lockedUntil, lastLoginAt, patientId, null);
    }
}
