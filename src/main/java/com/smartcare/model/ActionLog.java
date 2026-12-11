package com.smartcare.model;

/**
 * Describes one user action (action name, affected record id, previous value).
 *
 * <p>Retained from V1.0 for compatibility. It is not used by the application: undo uses
 * state snapshots in {@code com.smartcare.service.ClinicDataManager}, and the audit trail
 * uses {@link AuditEntry} (table {@code audit_logs}).</p>
 */
public class ActionLog {

    private final String action;
    private final String id;
    private final String previous;

    public ActionLog(String action, String id, String previous) {
        this.action = action;
        this.id = id;
        this.previous = previous;
    }

    public String getAction() { return action; }
    public String getId() { return id; }
    public String getPrevious() { return previous; }
}
