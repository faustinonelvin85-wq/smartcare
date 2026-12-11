package com.smartcare.repository.impl;

import com.smartcare.database.DatabaseConnection;
import com.smartcare.exception.DataAccessException;
import com.smartcare.model.AuditEntry;
import com.smartcare.model.PasswordHash;
import com.smartcare.model.Role;
import com.smartcare.model.UserAccount;
import com.smartcare.repository.UserRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** SQL for table {@code users}. Each write and its audit entry share one transaction. */
public class JdbcUserRepository implements UserRepository {

    private static final String COLUMNS = "user_id, username, full_name, role, password_hash, password_salt, "
            + "hash_iterations, hash_algorithm, must_change_password, is_active, failed_login_attempts, "
            + "locked_until, last_login_at, patient_id";

    private final DatabaseConnection db;

    public JdbcUserRepository(DatabaseConnection db) {
        this.db = Objects.requireNonNull(db);
    }

    @Override
    public Optional<UserAccount> findByUsername(String username) throws DataAccessException {
        return db.query(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUMNS + " FROM users WHERE username = ?")) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.<UserAccount>empty();
                }
            }
        }, "reading user " + username);
    }

    @Override
    public Optional<UserAccount> findById(int id) throws DataAccessException {
        return db.query(c -> {
            try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUMNS + " FROM users WHERE user_id = ?")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.<UserAccount>empty();
                }
            }
        }, "reading a user account");
    }

    @Override
    public List<UserAccount> findAll() throws DataAccessException {
        return db.query(c -> {
            List<UserAccount> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUMNS + " FROM users ORDER BY username");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(map(rs));
                }
            }
            return out;
        }, "reading user accounts");
    }

    @Override
    public int countActiveAdmins() throws DataAccessException {
        return db.query(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND is_active = 1");
                 ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }, "counting administrators");
    }

    @Override
    public UserAccount insert(UserAccount a, AuditEntry audit) throws DataAccessException {
        PasswordHash h = Objects.requireNonNull(a.passwordHash(), "password hash");
        return db.inTransaction(c -> {
            int id;
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO users (username, full_name, role, password_hash, password_salt, hash_iterations, "
                            + "hash_algorithm, must_change_password, is_active, patient_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, a.username());
                ps.setString(2, a.fullName());
                ps.setString(3, a.role().name());
                ps.setString(4, h.hash());
                ps.setString(5, h.salt());
                ps.setInt(6, h.iterations());
                ps.setString(7, h.algorithm());
                ps.setBoolean(8, a.mustChangePassword());
                ps.setBoolean(9, a.active());
                JdbcSupport.setNullableString(ps, 10, a.patientId());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    id = keys.getInt(1);
                }
            }
            audit(c, audit, String.valueOf(id));
            return new UserAccount(id, a.username(), a.fullName(), a.role(), a.active(), a.mustChangePassword(),
                    0, null, null, a.patientId(), h);
        }, "creating user " + a.username());
    }

    @Override
    public void updateProfile(UserAccount a, AuditEntry audit) throws DataAccessException {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE users SET full_name = ?, role = ?, is_active = ?, patient_id = ? WHERE user_id = ?")) {
                ps.setString(1, a.fullName());
                ps.setString(2, a.role().name());
                ps.setBoolean(3, a.active());
                JdbcSupport.setNullableString(ps, 4, a.patientId());
                ps.setInt(5, a.id());
                requireOne(ps.executeUpdate(), a.id());
            }
            audit(c, audit, null);
            return null;
        }, "updating user " + a.username());
    }

    @Override
    public void updatePassword(int userId, PasswordHash h, boolean mustChange, AuditEntry audit) throws DataAccessException {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE users SET password_hash = ?, password_salt = ?, hash_iterations = ?, hash_algorithm = ?, "
                            + "must_change_password = ?, failed_login_attempts = 0, locked_until = NULL WHERE user_id = ?")) {
                ps.setString(1, h.hash());
                ps.setString(2, h.salt());
                ps.setInt(3, h.iterations());
                ps.setString(4, h.algorithm());
                ps.setBoolean(5, mustChange);
                ps.setInt(6, userId);
                requireOne(ps.executeUpdate(), userId);
            }
            audit(c, audit, null);
            return null;
        }, "changing a password");
    }

    @Override
    public void recordFailedLogin(int userId, int failedAttempts, LocalDateTime lockedUntil, AuditEntry audit)
            throws DataAccessException {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE users SET failed_login_attempts = ?, locked_until = ? WHERE user_id = ?")) {
                ps.setInt(1, failedAttempts);
                ps.setObject(2, lockedUntil);
                ps.setInt(3, userId);
                ps.executeUpdate();
            }
            audit(c, audit, null);
            return null;
        }, "recording a failed sign-in");
    }

    @Override
    public void recordSuccessfulLogin(int userId, LocalDateTime when, AuditEntry audit) throws DataAccessException {
        db.inTransaction(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE users SET failed_login_attempts = 0, locked_until = NULL, last_login_at = ? WHERE user_id = ?")) {
                ps.setObject(1, when);
                ps.setInt(2, userId);
                ps.executeUpdate();
            }
            audit(c, audit, null);
            return null;
        }, "recording a sign-in");
    }

    private static void audit(Connection c, AuditEntry audit, String newUserId) throws SQLException {
        if (audit == null) {
            return;
        }
        AuditEntry e = audit;
        if (newUserId != null && e.entityId() == null) {
            e = new AuditEntry(e.id(), e.timestamp(), e.userId(), e.username(), e.role(), e.action(),
                    e.entityType(), newUserId, e.details());
        }
        JdbcAuditLogRepository.insert(c, e);
    }

    private static void requireOne(int updated, int userId) throws DataAccessException {
        if (updated != 1) {
            throw new DataAccessException("User account " + userId + " no longer exists");
        }
    }

    private static UserAccount map(ResultSet rs) throws SQLException {
        return new UserAccount(
                rs.getInt("user_id"),
                rs.getString("username"),
                rs.getString("full_name"),
                Role.valueOf(rs.getString("role")),
                rs.getBoolean("is_active"),
                rs.getBoolean("must_change_password"),
                rs.getInt("failed_login_attempts"),
                rs.getObject("locked_until", LocalDateTime.class),
                rs.getObject("last_login_at", LocalDateTime.class),
                rs.getString("patient_id"),
                new PasswordHash(rs.getString("password_hash"), rs.getString("password_salt"),
                        rs.getInt("hash_iterations"), rs.getString("hash_algorithm")));
    }
}
