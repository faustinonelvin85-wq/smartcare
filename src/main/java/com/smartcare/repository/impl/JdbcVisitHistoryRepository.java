package com.smartcare.repository.impl;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Patient;
import com.smartcare.model.VisitNode;
import com.smartcare.repository.ChangeSet;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * SQL for table {@code visit_history}. Each patient's rows, read oldest first, are pushed onto
 * the front of the patient's {@link VisitNode} linked list, so the list keeps its V1.0 order
 * (newest visit at the head).
 */
public class JdbcVisitHistoryRepository {

    /** Loads every visit into the matching patient's linked list; returns the number of rows. */
    public int loadInto(Connection c, Map<String, Patient> patients) throws SQLException {
        int count = 0;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT patient_id, visit_datetime, diagnosis, treatment FROM visit_history "
                        + "ORDER BY patient_id, visit_datetime, visit_id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Patient p = patients.get(rs.getString("patient_id"));
                if (p != null) {
                    LocalDateTime when = rs.getObject("visit_datetime", LocalDateTime.class);
                    p.addVisit(new VisitNode(when.toString(), rs.getString("diagnosis"), rs.getString("treatment")));
                    count++;
                }
            }
        }
        return count;
    }

    /** Applies one patient's visit change: remove the newest N rows, then append the new visits. */
    public void apply(Connection c, ChangeSet.VisitChange change) throws SQLException, DataAccessException {
        if (change.getRemoveNewest() > 0) {
            try (PreparedStatement ps = c.prepareStatement(
                    "DELETE FROM visit_history WHERE patient_id = ? ORDER BY visit_datetime DESC, visit_id DESC LIMIT ?")) {
                ps.setString(1, change.getPatientId());
                ps.setInt(2, change.getRemoveNewest());
                ps.executeUpdate();
            }
        }
        for (VisitNode v : change.getAppendOldestFirst()) {
            insert(c, change.getPatientId(), change.getAppointmentId(), v, change.getRecordedBy());
        }
    }

    public void insert(Connection c, String patientId, String appointmentId, VisitNode visit, Integer recordedBy)
            throws SQLException, DataAccessException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO visit_history (patient_id, appointment_id, visit_datetime, diagnosis, treatment, recorded_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, patientId);
            JdbcSupport.setNullableString(ps, 2, appointmentId);
            ps.setObject(3, JdbcSupport.parseVisitDate(visit.getDate()));
            ps.setString(4, visit.getDiagnosis());
            ps.setString(5, visit.getTreatment());
            JdbcSupport.setNullableInt(ps, 6, recordedBy);
            ps.executeUpdate();
        }
    }
}
