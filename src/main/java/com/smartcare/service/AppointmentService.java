package com.smartcare.service;

import static com.smartcare.util.InputValidator.isBlank;

import com.smartcare.model.Appointment;
import com.smartcare.model.AppointmentStatus;
import com.smartcare.model.Patient;
import com.smartcare.model.VisitNode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Appointment and queue business operations: booking, rescheduling, status changes,
 * priority adjustment and calling the next patient.
 *
 * <p>All mutations are validated, recorded for undo and written to MySQL together with their
 * audit-log entry and admin notification in one transaction (rolled back in the database and
 * in memory if saving fails). Staff-only operations require an admin session and return
 * false / null / an empty list otherwise.</p>
 */
public class AppointmentService {

    /** Placeholder written to a visit record when an appointment is completed. */
    static final String PENDING_CLINICIAN_ENTRY = "Pending clinician entry";

    private final ClinicDataManager data;
    private final QueueService queue;
    private final SessionManager session;

    public AppointmentService(ClinicDataManager data, QueueService queue, SessionManager session) {
        this.data = Objects.requireNonNull(data);
        this.queue = Objects.requireNonNull(queue);
        this.session = Objects.requireNonNull(session);
    }

    // ---------------------------------------------------------------- queries

    /** Returns the next booking ID (SC-2001, SC-2002, ...). */
    public String nextBookingId() {
        return data.nextBookingId();
    }

    /** All appointments in booking order (admin only). */
    public List<Appointment> allAppointments() {
        synchronized (data) {
            return session.isAdmin() ? new ArrayList<>(data.appointments.values()) : Collections.emptyList();
        }
    }

    /** Finds an appointment by booking ID (admin only; null otherwise). */
    public Appointment findAppointment(String id) {
        synchronized (data) {
            return session.isAdmin() ? data.appointments.get(id) : null;
        }
    }

    /** Waiting patients in serving order (admin only). */
    public List<Patient> waitingPatients() {
        return session.isAdmin() ? queue.waitingPatients() : Collections.emptyList();
    }

    // ---------------------------------------------------------------- booking

    /**
     * Registers the patient and books the appointment. The patient's priority category is
     * normalized and the score is computed here by {@link PriorityPolicy} (any score set by the
     * caller is replaced). Available to every role (patients and guests book their own visits).
     *
     * @return false if validation fails, the IDs already exist, the doctor already has that
     *         slot, or the booking could not be saved
     */
    public boolean book(Appointment a) {
        synchronized (data) {
            if (!BookingValidator.isValidNewBooking(a)
                    || data.appointments.containsKey(a.getId())
                    || data.patients.containsKey(a.getPatient().getId())
                    || hasConflict(a, null)) {
                return false;
            }
            Patient patient = a.getPatient();
            String category = PriorityPolicy.normalizeCategory(patient.getPriorityCategory());
            if (category == null) {
                return false;
            }
            patient.setPriority(category, PriorityPolicy.score(category, patient.getAge()));

            ClinicDataManager.State before = data.captureState();
            data.appointments.put(a.getId(), a);
            data.patients.put(patient.getId(), patient);
            queue.enqueue(patient);
            ClinicDataManager.Activity activity = ClinicDataManager.Activity.of(session.audit(
                    "BOOK_APPOINTMENT", "appointment", a.getId(),
                    "Patient " + patient.getId() + " (" + patient.getName() + ") with " + a.getDoctor() + " on "
                            + a.getDate() + " " + a.getTime() + "; category " + category
                            + ", score " + patient.getPriorityScore()))
                    .notify("New Booking", "New appointment booked for " + patient.getName() + " (" + a.getId() + ").",
                            a.getId());
            return data.commit(before, activity);
        }
    }

    // ---------------------------------------------------------------- staff operations

    /**
     * Changes the date, time, doctor and consultation type of an active appointment and
     * marks it Rescheduled (admin only). Rejects past dates and doctor/slot conflicts.
     */
    public boolean reschedule(String id, LocalDate date, String time, String doctor, String type) {
        synchronized (data) {
            if (!session.isAdmin()) {
                return false;
            }
            Appointment a = data.appointments.get(id);
            if (a == null || !AppointmentStatus.isActive(a.getStatus())
                    || date == null || date.isBefore(LocalDate.now())
                    || isBlank(time) || isBlank(doctor) || isBlank(type)) {
                return false;
            }
            Appointment candidate = new Appointment(a.getId(), a.getPatient(), doctor, date, time, type, a.getStatus());
            if (hasConflict(candidate, id)) {
                return false;
            }
            ClinicDataManager.State before = data.captureState();
            String old = a.getDoctor() + " " + a.getDate() + " " + a.getTime() + " (" + a.getConsultationType()
                    + ", " + a.getStatus() + ")";
            a.reschedule(date, time, doctor, type);
            a.setStatus(AppointmentStatus.RESCHEDULED);
            queue.rebuild(data.appointments.values());
            return data.commit(before, ClinicDataManager.Activity.of(session.audit(
                    "RESCHEDULE_APPOINTMENT", "appointment", id,
                    old + " -> " + doctor + " " + date + " " + time + " (" + type + ", Rescheduled)"))
                    .notify("Appointment Rescheduled",
                            "Appointment " + id + " for " + a.getPatient().getName() + " was rescheduled.", id));
        }
    }

    /**
     * Moves an appointment to a new status if the transition is allowed by
     * {@link AppointmentStatusPolicy} (admin only). Completing an appointment adds a visit
     * record to the patient's visit history.
     */
    public boolean updateStatus(String id, String status) {
        synchronized (data) {
            if (!session.isAdmin() || isBlank(status)) {
                return false;
            }
            Appointment a = data.appointments.get(id);
            if (a == null) {
                return false;
            }
            String next = AppointmentStatusPolicy.canonical(status);
            if (next == null || !AppointmentStatusPolicy.isValidTransition(a.getStatus(), next)) {
                return false;
            }
            ClinicDataManager.State before = data.captureState();
            String previous = a.getStatus();
            a.setStatus(next);
            if (AppointmentStatus.COMPLETED.equals(next)) {
                a.getPatient().addVisit(new VisitNode(LocalDateTime.now().toString(),
                        PENDING_CLINICIAN_ENTRY, PENDING_CLINICIAN_ENTRY));
            }
            queue.rebuild(data.appointments.values());
            return data.commit(before, ClinicDataManager.Activity.of(session.audit(
                    AppointmentStatus.CANCELLED.equals(next) ? "CANCEL_APPOINTMENT" : "UPDATE_STATUS",
                    "appointment", id, previous + " -> " + next))
                    .notify("Status Updated", "Appointment " + id + " for " + a.getPatient().getName()
                            + " changed from " + previous + " to " + next + ".", id));
        }
    }

    /** Changes the queue category (and recomputed score) of an active appointment's patient (admin only). */
    public boolean updatePriority(String id, String category) {
        synchronized (data) {
            if (!session.isAdmin() || isBlank(category)) {
                return false;
            }
            Appointment a = data.appointments.get(id);
            if (a == null || !AppointmentStatus.isActive(a.getStatus())) {
                return false;
            }
            String normalized = PriorityPolicy.normalizeCategory(category);
            if (normalized == null) {
                return false;
            }
            Patient p = a.getPatient();
            String previousCategory = p.getPriorityCategory();
            ClinicDataManager.State before = data.captureState();
            p.setPriority(normalized, PriorityPolicy.score(normalized, p.getAge()));
            data.patients.put(p.getId(), p);
            queue.rebuild(data.appointments.values());
            return data.commit(before, ClinicDataManager.Activity.of(session.audit(
                    "UPDATE_PRIORITY", "patient", p.getId(), previousCategory + " -> " + normalized
                            + " (score " + p.getPriorityScore() + ") for appointment " + id))
                    .notify("Priority Updated", "Priority for " + p.getName() + " changed from "
                            + previousCategory + " to " + normalized + ".", id));
        }
    }

    /**
     * Calls the highest-priority waiting patient: their active appointment becomes
     * "In Progress" and they leave the queue (admin only).
     *
     * @return the called patient, or null if nobody is waiting / not permitted / save failed
     */
    public Patient callNext() {
        synchronized (data) {
            if (!session.isAdmin()) {
                return null;
            }
            Patient p;
            while ((p = queue.peekNext()) != null) {
                Appointment target = firstActiveAppointmentOf(p.getId());
                if (target == null) {
                    queue.remove(p.getId());
                    continue;
                }
                ClinicDataManager.State before = data.captureState();
                queue.remove(p.getId());
                String previous = target.getStatus();
                target.setStatus(AppointmentStatus.IN_PROGRESS);
                boolean saved = data.commit(before, ClinicDataManager.Activity.of(session.audit(
                        "CALL_NEXT_PATIENT", "appointment", target.getId(),
                        previous + " -> In Progress; patient " + p.getId() + " score " + p.getPriorityScore()))
                        .notify("Patient Called",
                                p.getName() + " (" + target.getId() + ") was called for consultation.", target.getId()));
                return saved ? p : null;
            }
            return null;
        }
    }

    // ---------------------------------------------------------------- helpers

    private Appointment firstActiveAppointmentOf(String patientId) {
        for (Appointment a : data.appointments.values()) {
            if (a.getPatient().getId().equals(patientId) && AppointmentStatus.isActive(a.getStatus())) {
                return a;
            }
        }
        return null;
    }

    /** True when another active appointment already has the same doctor, date and time. */
    private boolean hasConflict(Appointment candidate, String exceptId) {
        for (Appointment e : data.appointments.values()) {
            if (!e.getId().equals(exceptId)
                    && AppointmentStatus.isActive(e.getStatus())
                    && e.getDoctor().equals(candidate.getDoctor())
                    && e.getDate().equals(candidate.getDate())
                    && e.getTime().equals(candidate.getTime())) {
                return true;
            }
        }
        return false;
    }
}
