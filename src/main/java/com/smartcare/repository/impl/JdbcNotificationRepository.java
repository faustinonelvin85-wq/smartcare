package com.smartcare.repository.impl;

import com.smartcare.database.DatabaseConnection;
import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Notification;
import com.smartcare.model.Role;
import com.smartcare.repository.ChangeSet;
import com.smartcare.repository.NotificationRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** SQL for table {@code notifications}. */
public class JdbcNotificationRepository implements NotificationRepository {

    /** Prefix of the IDs shown in the UI ("NOTIF-1001"). */
    public static final String ID_PREFIX = "NOTIF-";

    private final DatabaseConnection db;

    public JdbcNotificationRepository(DatabaseConnection db) {
        this.db = Objects.requireNonNull(db);
    }

    @Override
    public Notification add(String type, String message, Role recipient, String appointmentId) throws DataAccessException {
        return db.inTransaction(c -> {
            LocalDateTime now = LocalDateTime.now();
            long id = insert(c, new ChangeSet.NotificationDraft(type, message, appointmentId), recipient, now);
            return new Notification(ID_PREFIX + id, type, message, now, false);
        }, "saving a notification");
    }

    /** Inserts inside the caller's transaction and returns the new ID. */
    static long insert(Connection c, ChangeSet.NotificationDraft n, Role recipient, LocalDateTime when) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO notifications (notification_type, message, recipient_role, related_appointment_id, created_at) "
                        + "VALUES (?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, n.type());
            ps.setString(2, n.message());
            ps.setString(3, recipient == Role.PATIENT ? "PATIENT" : "ADMIN");
            JdbcSupport.setNullableString(ps, 4, n.appointmentId());
            ps.setObject(5, when);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    @Override
    public List<Notification> findInbox(Role recipient, int limit) throws DataAccessException {
        return db.query(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT notification_id, notification_type, message, created_at, is_read FROM notifications "
                            + "WHERE recipient_role = ? AND is_archived = 0 "
                            + "ORDER BY created_at DESC, notification_id DESC LIMIT ?")) {
                ps.setString(1, recipient.name());
                ps.setInt(2, Math.max(1, limit));
                List<Notification> out = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(new Notification(ID_PREFIX + rs.getLong(1), rs.getString(2), rs.getString(3),
                                rs.getObject(4, LocalDateTime.class), rs.getBoolean(5)));
                    }
                }
                return out;
            }
        }, "reading notifications");
    }

    @Override
    public int countUnread(Role recipient) throws DataAccessException {
        return db.query(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT COUNT(*) FROM notifications WHERE recipient_role = ? AND is_archived = 0 AND is_read = 0")) {
                ps.setString(1, recipient.name());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }, "counting unread notifications");
    }

    @Override
    public boolean markRead(long id) throws DataAccessException {
        return update("UPDATE notifications SET is_read = 1, read_at = COALESCE(read_at, NOW()) WHERE notification_id = ?",
                id, "marking a notification read") > 0;
    }

    @Override
    public int markAllRead(Role recipient) throws DataAccessException {
        return updateByRole("UPDATE notifications SET is_read = 1, read_at = COALESCE(read_at, NOW()) "
                + "WHERE recipient_role = ? AND is_archived = 0 AND is_read = 0", recipient, "marking notifications read");
    }

    @Override
    public int archiveAll(Role recipient) throws DataAccessException {
        return updateByRole("UPDATE notifications SET is_archived = 1, archived_at = NOW() "
                + "WHERE recipient_role = ? AND is_archived = 0", recipient, "archiving notifications");
    }

    @Override
    public boolean delete(long id) throws DataAccessException {
        return update("DELETE FROM notifications WHERE notification_id = ?", id, "deleting a notification") > 0;
    }

    private int update(String sql, long id, String context) throws DataAccessException {
        return db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setLong(1, id);
                return ps.executeUpdate();
            }
        }, context);
    }

    private int updateByRole(String sql, Role role, String context) throws DataAccessException {
        return db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, role.name());
                return ps.executeUpdate();
            }
        }, context);
    }
}
