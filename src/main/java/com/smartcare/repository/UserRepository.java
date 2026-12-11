package com.smartcare.repository;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.AuditEntry;
import com.smartcare.model.PasswordHash;
import com.smartcare.model.UserAccount;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Login accounts (table {@code users}). Every write takes the audit entry to store in the
 * same transaction (may be null).
 */
public interface UserRepository {

    Optional<UserAccount> findByUsername(String username) throws DataAccessException;

    Optional<UserAccount> findById(int id) throws DataAccessException;

    /** All accounts ordered by username. */
    List<UserAccount> findAll() throws DataAccessException;

    /** Number of active ADMIN accounts. */
    int countActiveAdmins() throws DataAccessException;

    /** Inserts the account (its {@code passwordHash} must be set) and returns it with its ID. */
    UserAccount insert(UserAccount account, AuditEntry audit) throws DataAccessException;

    /** Updates full name, role, active flag and linked patient. */
    void updateProfile(UserAccount account, AuditEntry audit) throws DataAccessException;

    /** Replaces the password verifier, sets the must-change flag and clears any lockout. */
    void updatePassword(int userId, PasswordHash hash, boolean mustChange, AuditEntry audit) throws DataAccessException;

    /** Stores the failed-attempt counter and optional lock time. */
    void recordFailedLogin(int userId, int failedAttempts, LocalDateTime lockedUntil, AuditEntry audit)
            throws DataAccessException;

    /** Resets the failed-attempt counter and stores the sign-in time. */
    void recordSuccessfulLogin(int userId, LocalDateTime when, AuditEntry audit) throws DataAccessException;
}
