package com.smartcare.repository.impl;

import com.smartcare.database.DatabaseConnection;
import com.smartcare.exception.DataAccessException;
import com.smartcare.repository.SettingsRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

/** SQL for table {@code system_settings}. */
public class JdbcSettingsRepository implements SettingsRepository {

    public static final String NEXT_PATIENT_NUMBER = "next_patient_number";
    public static final String NEXT_BOOKING_NUMBER = "next_booking_number";

    private final DatabaseConnection db;

    public JdbcSettingsRepository(DatabaseConnection db) {
        this.db = Objects.requireNonNull(db);
    }

    @Override
    public Optional<String> get(String key) throws DataAccessException {
        return db.query(c -> get(c, key), "reading setting " + key);
    }

    static Optional<String> get(Connection c, String key) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT setting_value FROM system_settings WHERE setting_key = ?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.ofNullable(rs.getString(1)) : Optional.empty();
            }
        }
    }

    static int getInt(Connection c, String key, int fallback) throws SQLException {
        Optional<String> v = get(c, key);
        try {
            return v.isPresent() ? Integer.parseInt(v.get().trim()) : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    /** Inserts or replaces a setting. */
    static void put(Connection c, String key, String value) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO system_settings (setting_key, setting_value) VALUES (?, ?) "
                        + "ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)")) {
            ps.setString(1, key);
            ps.setString(2, value);
            ps.executeUpdate();
        }
    }
}
