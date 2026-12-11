package com.smartcare.repository.impl;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Appointment;
import com.smartcare.model.DashboardStats;
import com.smartcare.model.Patient;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * SQL for tables {@code appointments} and {@code doctors}. Doctor names (as used by the UI) are
 * translated to {@code doctor_id} foreign keys; an unknown doctor name is added to {@code doctors}.
 */
public class JdbcAppointmentRepository {

    private final Map<String, Integer> doctorIds = new HashMap<>();

    public void insert(Connection c, Appointment a) throws SQLException, DataAccessException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO appointments (appointment_id, patient_id, doctor_id, appointment_date, appointment_time, "
                        + "consultation_type, status) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, a.getId());
            bind(c, ps, 2, a);
            ps.executeUpdate();
        }
    }

    public void update(Connection c, Appointment a) throws SQLException, DataAccessException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE appointments SET patient_id = ?, doctor_id = ?, appointment_date = ?, appointment_time = ?, "
                        + "consultation_type = ?, status = ? WHERE appointment_id = ?")) {
            bind(c, ps, 1, a);
            ps.setString(7, a.getId());
            if (ps.executeUpdate() != 1) {
                throw new DataAccessException("Appointment " + a.getId() + " no longer exists in the database "
                        + "(it may have been changed from another computer). Restart the application to reload.");
            }
        }
    }

    public void delete(Connection c, String appointmentId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM appointments WHERE appointment_id = ?")) {
            ps.setString(1, appointmentId);
            ps.executeUpdate();
        }
    }

    /** All appointments in booking order, each linked to its patient object from {@code patients}. */
    public List<Appointment> findAll(Connection c, Map<String, Patient> patients) throws SQLException, DataAccessException {
        List<Appointment> out = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT a.appointment_id, a.patient_id, d.full_name AS doctor, a.appointment_date, a.appointment_time, "
                        + "a.consultation_type, a.status FROM appointments a JOIN doctors d ON d.doctor_id = a.doctor_id "
                        + "ORDER BY a.sort_order");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Patient p = patients.get(rs.getString("patient_id"));
                if (p == null) {
                    throw new DataAccessException("Appointment " + rs.getString("appointment_id")
                            + " refers to a missing patient " + rs.getString("patient_id"));
                }
                out.add(new Appointment(
                        rs.getString("appointment_id"),
                        p,
                        rs.getString("doctor"),
                        rs.getObject("appointment_date", LocalDate.class),
                        JdbcSupport.formatSlot(rs.getObject("appointment_time", LocalTime.class)),
                        rs.getString("consultation_type"),
                        rs.getString("status")));
            }
        }
        return out;
    }

    public boolean exists(Connection c, String appointmentId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM appointments WHERE appointment_id = ?")) {
            ps.setString(1, appointmentId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Dashboard statistics with the same definitions as {@code MetricsService.calculate}. */
    public DashboardStats stats(Connection c, LocalDate today, int highPriorityScore, int patientCount) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) AS total, "
                        + "COALESCE(SUM(a.appointment_date = ?), 0) AS today, "
                        + "COALESCE(SUM(a.status IN ('Scheduled','Rescheduled')), 0) AS waiting, "
                        + "COALESCE(SUM(a.status = 'Scheduled'), 0) AS scheduled, "
                        + "COALESCE(SUM(a.status = 'Completed'), 0) AS completed, "
                        + "COALESCE(SUM(a.status IN ('Scheduled','Rescheduled') AND p.priority_category = 'Emergency'), 0) AS emergencies, "
                        + "COALESCE(SUM(a.status = 'Scheduled' AND p.priority_score >= ?), 0) AS high_prio "
                        + "FROM appointments a JOIN patients p ON p.patient_id = a.patient_id")) {
            ps.setObject(1, today);
            ps.setInt(2, highPriorityScore);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new DashboardStats(rs.getLong("total"), rs.getLong("today"), rs.getLong("waiting"),
                        rs.getLong("scheduled"), rs.getLong("completed"), rs.getLong("emergencies"),
                        rs.getLong("high_prio"), patientCount);
            }
        }
    }

    private void bind(Connection c, PreparedStatement ps, int start, Appointment a) throws SQLException, DataAccessException {
        ps.setString(start, a.getPatient().getId());
        ps.setInt(start + 1, doctorId(c, a.getDoctor()));
        ps.setObject(start + 2, a.getDate());
        ps.setObject(start + 3, JdbcSupport.parseSlot(a.getTime()));
        ps.setString(start + 4, a.getConsultationType());
        ps.setString(start + 5, a.getStatus());
    }

    /** {@code doctor_id} for the name, inserting the doctor when missing. */
    int doctorId(Connection c, String name) throws SQLException, DataAccessException {
        if (name == null || name.isBlank()) {
            throw new DataAccessException("Doctor is missing");
        }
        Integer cached = doctorIds.get(name);
        if (cached != null) {
            return cached;
        }
        Integer existing = findDoctor(c, name);
        if (existing != null) {
            doctorIds.put(name, existing);
            return existing;
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT IGNORE INTO doctors (full_name) VALUES (?)")) {
            ps.setString(1, name);
            ps.executeUpdate();
        }
        // Not cached: if the surrounding transaction rolls back, the new row disappears again.
        Integer created = findDoctor(c, name);
        if (created == null) {
            throw new DataAccessException("Could not register doctor '" + name + "'");
        }
        return created;
    }

    private static Integer findDoctor(Connection c, String name) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT doctor_id FROM doctors WHERE full_name = ?")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : null;
            }
        }
    }
}
