package com.smartcare.model;

import java.time.LocalDateTime;

/**
 * One audit-log row: who did what to which record, and when (table {@code audit_logs}).
 *
 * @param id         database id (null before it is stored)
 * @param timestamp  when the action happened
 * @param userId     signed-in user's id, or null (guest / patient kiosk without account)
 * @param username   signed-in username at the time, or null
 * @param role       session role at the time (ADMIN, PATIENT or GUEST)
 * @param action     short action code, e.g. BOOK_APPOINTMENT, UPDATE_STATUS, LOGIN_FAILED
 * @param entityType record type, e.g. appointment, patient, user (may be null)
 * @param entityId   record id, e.g. SC-2001 (may be null)
 * @param details    human-readable details including old and new values (may be null)
 */
public record AuditEntry(
        Long id,
        LocalDateTime timestamp,
        Integer userId,
        String username,
        String role,
        String action,
        String entityType,
        String entityId,
        String details) {

    /** Maximum stored length of {@link #details} (column size). */
    public static final int MAX_DETAILS = 1000;

    public AuditEntry {
        if (details != null && details.length() > MAX_DETAILS) {
            details = details.substring(0, MAX_DETAILS - 3) + "...";
        }
    }
}
