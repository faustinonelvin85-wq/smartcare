package com.smartcare.repository.impl;

import com.smartcare.config.AppConfig;
import com.smartcare.database.DatabaseConnection;
import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Appointment;
import com.smartcare.model.AuditEntry;
import com.smartcare.model.DashboardStats;
import com.smartcare.model.Patient;
import com.smartcare.model.Role;
import com.smartcare.repository.ChangeSet;
import com.smartcare.repository.DataRepository;
import com.smartcare.repository.DataSnapshot;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * MySQL implementation of {@link DataRepository}. Coordinates the table repositories so that
 * one user action (its record changes, audit entries and notifications) is written in a single
 * transaction with commit / rollback.
 */
public class JdbcClinicRepository implements DataRepository {

    private final DatabaseConnection db;
    private final JdbcPatientRepository patients = new JdbcPatientRepository();
    private final JdbcAppointmentRepository appointments = new JdbcAppointmentRepository();
    private final JdbcVisitHistoryRepository visits = new JdbcVisitHistoryRepository();

    public JdbcClinicRepository(DatabaseConnection db) {
        this.db = Objects.requireNonNull(db);
    }

    @Override
    public Optional<DataSnapshot> load() throws DataAccessException {
        return Optional.of(db.query(this::readAll, "loading clinic records"));
    }

    /** Reads every record with the caller's connection (also used to validate a migration). */
    public DataSnapshot readAll(Connection c) throws SQLException, DataAccessException {
        Map<String, Patient> patientMap = patients.findAll(c);
        visits.loadInto(c, patientMap);
        List<Appointment> list = appointments.findAll(c, patientMap);
        int nextPatient = JdbcSettingsRepository.getInt(c, JdbcSettingsRepository.NEXT_PATIENT_NUMBER,
                AppConfig.FIRST_PATIENT_NUMBER);
        int nextBooking = JdbcSettingsRepository.getInt(c, JdbcSettingsRepository.NEXT_BOOKING_NUMBER,
                AppConfig.FIRST_BOOKING_NUMBER);
        // Never hand out an ID that is already used, even if the counter row was edited by hand.
        for (String id : patientMap.keySet()) {
            nextPatient = Math.max(nextPatient, JdbcSupport.numberOf(id) + 1);
        }
        for (Appointment a : list) {
            nextBooking = Math.max(nextBooking, JdbcSupport.numberOf(a.getId()) + 1);
        }
        return new DataSnapshot(list, patientMap, nextPatient, nextBooking);
    }

    @Override
    public void apply(ChangeSet changes) throws DataAccessException {
        db.inTransaction(c -> {
            write(c, changes);
            return null;
        }, "saving changes");
    }

    /**
     * Writes the change set with the caller's connection (inside the caller's transaction).
     * Order matters for the foreign keys: patients before their appointments, appointments
     * before visits that reference them, and deletions of appointments before their patient.
     */
    public void write(Connection c, ChangeSet changes) throws SQLException, DataAccessException {
        for (Patient p : changes.getInsertedPatients()) {
            patients.insert(c, p);
        }
        for (Patient p : changes.getUpdatedPatients()) {
            patients.update(c, p);
        }
        for (String id : changes.getDeletedAppointmentIds()) {
            appointments.delete(c, id);
        }
        for (Appointment a : changes.getUpdatedAppointments()) {
            appointments.update(c, a);
        }
        for (Appointment a : changes.getInsertedAppointments()) {
            appointments.insert(c, a);
        }
        for (ChangeSet.VisitChange v : changes.getVisitChanges()) {
            visits.apply(c, v);
        }
        for (String id : changes.getDeletedPatientIds()) {
            patients.delete(c, id);
        }
        if (changes.getNextPatientNumber() != null) {
            JdbcSettingsRepository.put(c, JdbcSettingsRepository.NEXT_PATIENT_NUMBER,
                    String.valueOf(changes.getNextPatientNumber()));
        }
        if (changes.getNextBookingNumber() != null) {
            JdbcSettingsRepository.put(c, JdbcSettingsRepository.NEXT_BOOKING_NUMBER,
                    String.valueOf(changes.getNextBookingNumber()));
        }
        for (AuditEntry e : changes.getAuditEntries()) {
            JdbcAuditLogRepository.insert(c, e);
        }
        LocalDateTime now = LocalDateTime.now();
        for (ChangeSet.NotificationDraft n : changes.getNotifications()) {
            JdbcNotificationRepository.insert(c, n, Role.ADMIN, now);
        }
    }

    @Override
    public DashboardStats dashboardStats(LocalDate today) throws DataAccessException {
        return db.query(c -> appointments.stats(c, today, DashboardStats.HIGH_PRIORITY_SCORE, patients.count(c)),
                "reading dashboard statistics");
    }

    @Override
    public List<String> searchPatientIds(String query, int limit) throws DataAccessException {
        return db.query(c -> patients.searchIds(c, query, limit), "searching patients");
    }

    /** True when the patient row exists (used by the legacy migrator inside its transaction). */
    public boolean patientExists(Connection c, String patientId) throws SQLException {
        return patients.exists(c, patientId);
    }

    /** True when the appointment row exists (used by the legacy migrator inside its transaction). */
    public boolean appointmentExists(Connection c, String appointmentId) throws SQLException {
        return appointments.exists(c, appointmentId);
    }

}
