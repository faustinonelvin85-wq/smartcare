package com.smartcare.service;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.AuditEntry;
import com.smartcare.repository.AuditLogRepository;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Read access to the audit trail for administrators. */
public class AuditService {

    /** Most entries shown at once. */
    public static final int DEFAULT_LIMIT = 300;

    private final SessionManager session;
    private final AuditLogRepository auditLog;

    public AuditService(SessionManager session, AuditLogRepository auditLog) {
        this.session = Objects.requireNonNull(session);
        this.auditLog = Objects.requireNonNull(auditLog);
    }

    /** Newest entries first, optionally filtered by text (admin only). */
    public List<AuditEntry> recent(String filter) {
        if (!session.isAdmin()) {
            return Collections.emptyList();
        }
        try {
            return auditLog.findRecent(DEFAULT_LIMIT, filter);
        } catch (DataAccessException ex) {
            System.err.println("Could not read the audit log: " + ex.getMessage());
            return Collections.emptyList();
        }
    }
}
