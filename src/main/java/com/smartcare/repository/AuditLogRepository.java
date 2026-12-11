package com.smartcare.repository;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.AuditEntry;

import java.util.List;

/** Audit trail (table {@code audit_logs}). */
public interface AuditLogRepository {

    /** Stores one entry in its own transaction. */
    void record(AuditEntry entry) throws DataAccessException;

    /**
     * Newest entries first.
     *
     * @param filter text matched against action, user, record ID and details (null or blank: all)
     */
    List<AuditEntry> findRecent(int limit, String filter) throws DataAccessException;
}
