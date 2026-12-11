package com.smartcare.service;

import com.smartcare.config.AppConfig;
import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Appointment;
import com.smartcare.model.AuditEntry;
import com.smartcare.model.Patient;
import com.smartcare.repository.ChangeSet;
import com.smartcare.repository.DataRepository;
import com.smartcare.repository.DataSnapshot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Owns the in-memory clinic records (appointment table, patient hash table, visit-history
 * linked lists and ID sequences) and keeps them in step with MySQL.
 *
 * <p>The records are loaded from the database at start-up into the same data structures V1.0
 * used, so the queue, hash-table lookups and linked lists work unchanged. Every mutating
 * service operation follows one transaction pattern:</p>
 * <ol>
 *   <li>{@link #captureState()} copies the records;</li>
 *   <li>the service changes the records;</li>
 *   <li>{@link #commit(State, Activity)} computes only the changed rows ({@link ChangeSetBuilder})
 *       and writes them, with the action's audit entry and notification, in one database
 *       transaction. If the database rejects it, the transaction is rolled back and the
 *       in-memory records are restored, so memory and database never disagree.</li>
 * </ol>
 *
 * <p>The record tables are package-private: only services in this package may change them.
 * The UI uses {@link #load()}, {@link #undo()} and {@link #getLastPersistenceError()}.</p>
 */
public class ClinicDataManager {

    /** Audit entry and optional notification stored together with a change. */
    record Activity(AuditEntry audit, ChangeSet.NotificationDraft notification) {

        static Activity of(AuditEntry audit) {
            return new Activity(audit, null);
        }

        Activity notify(String type, String message, String appointmentId) {
            return new Activity(audit, new ChangeSet.NotificationDraft(type, message, appointmentId));
        }
    }

    private final DataRepository repository;
    private final QueueService queue;
    private final SessionManager session;

    /** Appointment table keyed by booking ID (insertion order preserved). */
    final Map<String, Appointment> appointments = new LinkedHashMap<>();
    /** Patient hash table keyed by patient ID. */
    final Map<String, Patient> patients = new HashMap<>();

    private int patientSequence = AppConfig.FIRST_PATIENT_NUMBER;
    private int bookingSequence = AppConfig.FIRST_BOOKING_NUMBER;
    /** Counter values last confirmed by the database (an ID handed out but never saved is not stored). */
    private int storedPatientSequence = AppConfig.FIRST_PATIENT_NUMBER;
    private int storedBookingSequence = AppConfig.FIRST_BOOKING_NUMBER;

    /** Undo history: most recent pre-change state on top. Kept in memory only. */
    private final Deque<UndoEntry> undoStack = new ArrayDeque<>();
    private String lastPersistenceError;
    private boolean loaded;

    public ClinicDataManager(DataRepository repository, QueueService queue, SessionManager session) {
        this.repository = Objects.requireNonNull(repository);
        this.queue = Objects.requireNonNull(queue);
        this.session = Objects.requireNonNull(session);
    }

    // ---------------------------------------------------------------- ID generation

    /** Returns the next patient ID (P-1001, P-1002, ...). */
    synchronized String nextPatientId() {
        return "P-" + patientSequence++;
    }

    /** Returns the next booking ID (SC-2001, SC-2002, ...). */
    synchronized String nextBookingId() {
        return "SC-" + bookingSequence++;
    }

    // ---------------------------------------------------------------- loading

    /**
     * Loads all records from the database, replacing the in-memory records and rebuilding the
     * queue. On failure the current records are kept and the error is available from
     * {@link #getLastPersistenceError()}.
     *
     * @return true when the data was loaded
     */
    public synchronized boolean load() {
        try {
            Optional<DataSnapshot> stored = repository.load();
            appointments.clear();
            patients.clear();
            undoStack.clear();
            if (stored.isPresent()) {
                DataSnapshot s = stored.get();
                patientSequence = Math.max(AppConfig.FIRST_PATIENT_NUMBER, s.getPatientSequence());
                bookingSequence = Math.max(AppConfig.FIRST_BOOKING_NUMBER, s.getBookingSequence());
                patients.putAll(s.getPatients());
                for (Appointment a : s.getAppointments()) {
                    if (a != null && a.getId() != null && a.getPatient() != null && a.getPatient().getId() != null) {
                        appointments.put(a.getId(), a);
                        patients.putIfAbsent(a.getPatient().getId(), a.getPatient());
                    }
                }
            }
            storedPatientSequence = patientSequence;
            storedBookingSequence = bookingSequence;
            queue.rebuild(appointments.values());
            lastPersistenceError = null;
            loaded = true;
            return true;
        } catch (DataAccessException ex) {
            lastPersistenceError = "Could not load SmartCare data: " + ex.getMessage();
            System.err.println(lastPersistenceError);
            return false;
        }
    }

    /** True after a successful {@link #load()}. */
    public synchronized boolean isLoaded() {
        return loaded;
    }

    /** Message describing the most recent load/save failure, or null after a successful save. */
    public synchronized String getLastPersistenceError() {
        return lastPersistenceError;
    }

    // ---------------------------------------------------------------- queries for services

    /** Patient IDs matching the text, from the database search (package-private for services). */
    synchronized List<String> searchPatientIds(String query, int limit) throws DataAccessException {
        return repository.searchPatientIds(query, limit);
    }

    DataRepository repository() {
        return repository;
    }

    // ---------------------------------------------------------------- transactions & undo

    /** Deep-copies the current records so they can be restored later. */
    synchronized State captureState() {
        Map<String, Patient> patientCopies = new HashMap<>();
        for (Map.Entry<String, Patient> e : patients.entrySet()) {
            patientCopies.put(e.getKey(), e.getValue().copy());
        }
        Map<String, Patient> copiedById = new HashMap<>(patientCopies);
        List<Appointment> appointmentCopies = new ArrayList<>();
        for (Appointment a : appointments.values()) {
            Patient p = copiedById.computeIfAbsent(a.getPatient().getId(), k -> a.getPatient().copy());
            appointmentCopies.add(a.copyWithPatient(p));
        }
        return new State(appointmentCopies, patientCopies, patientSequence, bookingSequence);
    }

    /**
     * Completes a change: writes the changed rows plus the activity's audit entry and
     * notification in one transaction and pushes {@code before} for undo. If the database
     * rejects the change, the records are restored to {@code before} and false is returned.
     */
    synchronized boolean commit(State before, Activity activity) {
        ChangeSet changes = ChangeSetBuilder.diff(before.appointments, before.patients,
                appointments.values(), patients, session.getUserId());
        addCounters(changes);
        if (activity != null) {
            changes.audit(activity.audit()).notify(activity.notification());
        }
        try {
            repository.apply(changes);
        } catch (DataAccessException ex) {
            lastPersistenceError = "Could not save SmartCare data: " + ex.getMessage();
            System.err.println(lastPersistenceError);
            restore(before);
            return false;
        }
        storedPatientSequence = patientSequence;
        storedBookingSequence = bookingSequence;
        lastPersistenceError = null;
        undoStack.push(new UndoEntry(before, activity == null || activity.audit() == null
                ? "change" : activity.audit().action() + " " + nullToEmpty(activity.audit().entityId())));
        return true;
    }

    private void addCounters(ChangeSet changes) {
        if (patientSequence != storedPatientSequence) {
            changes.nextPatientNumber(patientSequence);
        }
        if (bookingSequence != storedBookingSequence) {
            changes.nextBookingNumber(bookingSequence);
        }
    }

    /**
     * Reverts the most recent change (admin only) and stores the reverted rows. Returns false
     * when there is nothing to undo, the session is not an admin, or the database rejects the
     * reverted state (in which case nothing changes).
     */
    public synchronized boolean undo() {
        if (!session.isAdmin() || undoStack.isEmpty()) {
            return false;
        }
        State current = captureState();
        UndoEntry previous = undoStack.peek();
        restore(previous.state);
        ChangeSet changes = ChangeSetBuilder.diff(current.appointments, current.patients,
                appointments.values(), patients, session.getUserId());
        addCounters(changes);
        changes.audit(session.audit("UNDO", null, null, "Undid: " + previous.label.trim()));
        try {
            repository.apply(changes);
        } catch (DataAccessException ex) {
            lastPersistenceError = "Could not save SmartCare data: " + ex.getMessage();
            System.err.println(lastPersistenceError);
            restore(current);
            return false;
        }
        undoStack.pop();
        storedPatientSequence = patientSequence;
        storedBookingSequence = bookingSequence;
        lastPersistenceError = null;
        return true;
    }

    private void restore(State state) {
        appointments.clear();
        patients.clear();
        patients.putAll(state.patients);
        for (Appointment a : state.appointments) {
            appointments.put(a.getId(), a);
        }
        patientSequence = state.patientSequence;
        bookingSequence = state.bookingSequence;
        queue.rebuild(appointments.values());
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /** Immutable pre-change copy of the records, used for undo and rollback. */
    static final class State {
        private final List<Appointment> appointments;
        private final Map<String, Patient> patients;
        private final int patientSequence;
        private final int bookingSequence;

        private State(List<Appointment> appointments, Map<String, Patient> patients,
                      int patientSequence, int bookingSequence) {
            this.appointments = appointments;
            this.patients = patients;
            this.patientSequence = patientSequence;
            this.bookingSequence = bookingSequence;
        }
    }

    private static final class UndoEntry {
        private final State state;
        private final String label;

        private UndoEntry(State state, String label) {
            this.state = state;
            this.label = label;
        }
    }
}
