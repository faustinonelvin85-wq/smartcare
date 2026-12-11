package com.smartcare.repository.impl;

import static com.smartcare.repository.impl.JdbcSupport.setNullableString;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Patient;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SQL for table {@code patients}. Methods take the caller's connection so several repositories
 * can take part in one transaction (see {@link JdbcClinicRepository#apply}).
 */
public class JdbcPatientRepository {

    private static final String COLUMNS = "patient_id, full_name, phone, email, location, age, sex, symptoms, "
            + "priority_category, priority_score, arrival_at";

    public void insert(Connection c, Patient p) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO patients (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, p.getId());
            bindDetails(ps, 2, p);
            ps.setObject(11, p.getArrival());
            ps.executeUpdate();
        }
    }

    public void update(Connection c, Patient p) throws SQLException, DataAccessException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE patients SET full_name = ?, phone = ?, email = ?, location = ?, age = ?, sex = ?, "
                        + "symptoms = ?, priority_category = ?, priority_score = ?, arrival_at = ? WHERE patient_id = ?")) {
            bindDetails(ps, 1, p);
            ps.setObject(10, p.getArrival());
            ps.setString(11, p.getId());
            if (ps.executeUpdate() != 1) {
                throw new DataAccessException("Patient " + p.getId() + " no longer exists in the database "
                        + "(it may have been changed from another computer). Restart the application to reload.");
            }
        }
    }

    public void delete(Connection c, String patientId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM patients WHERE patient_id = ?")) {
            ps.setString(1, patientId);
            ps.executeUpdate();
        }
    }

    /** All patients keyed by ID (visit history not included; see {@link JdbcVisitHistoryRepository}). */
    public Map<String, Patient> findAll(Connection c) throws SQLException {
        Map<String, Patient> out = new LinkedHashMap<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT " + COLUMNS + " FROM patients ORDER BY arrival_at, patient_id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Patient p = Patient.fromStorage(
                        rs.getString("patient_id"),
                        rs.getString("full_name"),
                        rs.getString("phone"),
                        nullToEmpty(rs.getString("email")),
                        nullToEmpty(rs.getString("location")),
                        rs.getInt("age"),
                        rs.getString("sex"),
                        rs.getString("symptoms"),
                        rs.getString("priority_category"),
                        rs.getInt("priority_score"),
                        rs.getObject("arrival_at", LocalDateTime.class));
                out.put(p.getId(), p);
            }
        }
        return out;
    }

    public boolean exists(Connection c, String patientId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM patients WHERE patient_id = ?")) {
            ps.setString(1, patientId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** IDs whose patient ID, name or phone contains the text (case-insensitive). */
    public List<String> searchIds(Connection c, String query, int limit) throws SQLException {
        String q = query.trim();
        String digits = q.replaceAll("[\\s()+-]", "");
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT patient_id FROM patients "
                        + "WHERE patient_id LIKE ? OR full_name LIKE ? OR phone LIKE ? OR email LIKE ? "
                        + "ORDER BY (patient_id = ?) DESC, full_name, patient_id LIMIT ?")) {
            String pattern = JdbcSupport.containsPattern(q);
            ps.setString(1, pattern);
            ps.setString(2, pattern);
            ps.setString(3, JdbcSupport.containsPattern(digits.isEmpty() ? q : digits));
            ps.setString(4, pattern);
            ps.setString(5, q);
            ps.setInt(6, Math.max(1, limit));
            List<String> ids = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getString(1));
                }
            }
            return ids;
        }
    }

    public int count(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM patients"); ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static void bindDetails(PreparedStatement ps, int start, Patient p) throws SQLException {
        ps.setString(start, p.getName());
        ps.setString(start + 1, p.getPhone());
        setNullableString(ps, start + 2, p.getEmail());
        setNullableString(ps, start + 3, p.getLocation());
        ps.setInt(start + 4, p.getAge());
        ps.setString(start + 5, p.getSex());
        ps.setString(start + 6, p.getSymptoms());
        ps.setString(start + 7, p.getPriorityCategory());
        ps.setInt(start + 8, p.getPriorityScore());
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
