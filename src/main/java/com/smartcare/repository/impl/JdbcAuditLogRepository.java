package com.smartcare.repository.impl;

import com.smartcare.database.DatabaseConnection;
import com.smartcare.exception.DataAccessException;
import com.smartcare.model.AuditEntry;
import com.smartcare.repository.AuditLogRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** SQL for table {@code audit_logs}. */
public class JdbcAuditLogRepository implements AuditLogRepository {

    private final DatabaseConnection db;

    public JdbcAuditLogRepository(DatabaseConnection db) {
        this.db = Objects.requireNonNull(db);
    }

    @Override
    public void record(AuditEntry entry) throws DataAccessException {
        db.inTransaction(c -> {
            insert(c, entry);
            return null;
        }, "writing the audit log");
    }

    /** Inserts inside the caller's transaction. */
    static void insert(Connection c, AuditEntry e) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO audit_logs (user_id, username, user_role, action, entity_type, entity_id, details, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            JdbcSupport.setNullableInt(ps, 1, e.userId());
            JdbcSupport.setNullableString(ps, 2, e.username());
            ps.setString(3, e.role() == null ? "GUEST" : e.role());
            ps.setString(4, e.action());
            JdbcSupport.setNullableString(ps, 5, e.entityType());
            JdbcSupport.setNullableString(ps, 6, e.entityId());
            JdbcSupport.setNullableString(ps, 7, e.details());
            ps.setObject(8, e.timestamp() == null ? LocalDateTime.now() : e.timestamp());
            ps.executeUpdate();
        }
    }

    @Override
    public List<AuditEntry> findRecent(int limit, String filter) throws DataAccessException {
        return db.query(c -> {
            boolean filtered = filter != null && !filter.isBlank();
            String sql = "SELECT audit_id, created_at, user_id, username, user_role, action, entity_type, entity_id, details "
                    + "FROM audit_logs "
                    + (filtered ? "WHERE action LIKE ? OR username LIKE ? OR entity_id LIKE ? OR details LIKE ? " : "")
                    + "ORDER BY created_at DESC, audit_id DESC LIMIT ?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                int i = 1;
                if (filtered) {
                    String p = JdbcSupport.containsPattern(filter.trim());
                    for (int k = 0; k < 4; k++) {
                        ps.setString(i++, p);
                    }
                }
                ps.setInt(i, Math.max(1, limit));
                List<AuditEntry> out = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(new AuditEntry(rs.getLong("audit_id"),
                                rs.getObject("created_at", LocalDateTime.class),
                                rs.getObject("user_id", Integer.class),
                                rs.getString("username"), rs.getString("user_role"), rs.getString("action"),
                                rs.getString("entity_type"), rs.getString("entity_id"), rs.getString("details")));
                    }
                }
                return out;
            }
        }, "reading the audit log");
    }
}
