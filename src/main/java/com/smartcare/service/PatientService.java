package com.smartcare.service;

import static com.smartcare.util.InputValidator.isBlank;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Appointment;
import com.smartcare.model.AppointmentStatus;
import com.smartcare.model.Patient;
import com.smartcare.model.Role;
import com.smartcare.model.VisitNode;
import com.smartcare.model.VisitRecord;
import com.smartcare.util.InputValidator;
import com.smartcare.util.SecurityUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Patient records: registration support, staff view/update/delete/search, visit history and
 * patient-facing appointment tracking. (Patients are registered together with their first
 * booking through {@link AppointmentService#book}.)
 */
public class PatientService {

    /** Most search results returned to the UI. */
    public static final int SEARCH_LIMIT = 500;

    private static final Comparator<Patient> BY_ID =
            Comparator.comparingInt((Patient p) -> numberOf(p.getId())).thenComparing(Patient::getId);

    private final ClinicDataManager data;
    private final QueueService queue;
    private final SessionManager session;

    public PatientService(ClinicDataManager data, QueueService queue, SessionManager session) {
        this.data = Objects.requireNonNull(data);
        this.queue = Objects.requireNonNull(queue);
        this.session = Objects.requireNonNull(session);
    }

    /** Returns the next patient ID (P-1001, P-1002, ...). */
    public String nextPatientId() {
        return data.nextPatientId();
    }

    /** Number of registered patients. */
    public int patientCount() {
        synchronized (data) {
            return data.patients.size();
        }
    }

    // ---------------------------------------------------------------- staff: view / search

    /** All patients ordered by ID (admin only). */
    public List<Patient> allPatients() {
        if (!session.isAdmin()) {
            return Collections.emptyList();
        }
        synchronized (data) {
            List<Patient> list = new ArrayList<>(data.patients.values());
            list.sort(BY_ID);
            return list;
        }
    }

    /** One patient by ID (admin only; null otherwise). */
    public Patient findPatient(String id) {
        if (!session.isAdmin() || isBlank(id)) {
            return null;
        }
        synchronized (data) {
            return data.patients.get(id.trim());
        }
    }

    /**
     * Patients whose ID, name, phone or email contains the text (admin only). The search runs
     * in MySQL; if the database cannot be reached the same filter runs on the loaded records.
     * A blank query returns every patient.
     */
    public List<Patient> searchPatients(String query) {
        if (!session.isAdmin()) {
            return Collections.emptyList();
        }
        if (isBlank(query)) {
            return allPatients();
        }
        List<String> ids;
        try {
            ids = data.searchPatientIds(query.trim(), SEARCH_LIMIT);
        } catch (DataAccessException ex) {
            System.err.println("Patient search fell back to loaded records: " + ex.getMessage());
            return filterInMemory(query);
        }
        List<Patient> result = new ArrayList<>();
        synchronized (data) {
            for (String id : ids) {
                Patient p = data.patients.get(id);
                if (p != null) {
                    result.add(p);
                }
            }
        }
        return result;
    }

    private List<Patient> filterInMemory(String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        String phone = InputValidator.normalizePhone(query);
        List<Patient> out = new ArrayList<>();
        for (Patient p : allPatients()) {
            if (p.getId().toLowerCase(Locale.ROOT).contains(q)
                    || p.getName().toLowerCase(Locale.ROOT).contains(q)
                    || (!phone.isEmpty() && InputValidator.normalizePhone(p.getPhone()).contains(phone))
                    || (p.getEmail() != null && p.getEmail().toLowerCase(Locale.ROOT).contains(q))) {
                out.add(p);
            }
        }
        return out;
    }

    /** Appointments of one patient in booking order (admin only). */
    public List<Appointment> appointmentsOf(String patientId) {
        if (!session.isAdmin() || isBlank(patientId)) {
            return Collections.emptyList();
        }
        List<Appointment> result = new ArrayList<>();
        synchronized (data) {
            for (Appointment a : data.appointments.values()) {
                if (a.getPatient().getId().equals(patientId)) {
                    result.add(a);
                }
            }
        }
        return result;
    }

    /** Visit history of one patient, newest first, read from its linked list (admin only). */
    public List<VisitNode> visitHistory(String patientId) {
        Patient p = findPatient(patientId);
        if (p == null) {
            return Collections.emptyList();
        }
        List<VisitNode> out = new ArrayList<>();
        synchronized (data) {
            for (VisitNode n = p.getVisitHistoryHead(); n != null; n = n.getNext()) {
                out.add(n);
            }
        }
        return out;
    }

    /** Every visit of every patient, newest first (admin only). */
    public List<VisitRecord> allVisits() {
        if (!session.isAdmin()) {
            return Collections.emptyList();
        }
        List<VisitRecord> out = new ArrayList<>();
        synchronized (data) {
            for (Patient p : data.patients.values()) {
                for (VisitNode n = p.getVisitHistoryHead(); n != null; n = n.getNext()) {
                    out.add(new VisitRecord(p.getId(), p.getName(), n.getDate(), n.getDiagnosis(), n.getTreatment()));
                }
            }
        }
        out.sort(Comparator.comparing(VisitRecord::date, Comparator.nullsLast(Comparator.reverseOrder())));
        return out;
    }

    // ---------------------------------------------------------------- staff: update / delete

    /**
     * Updates a patient's registration details (admin only) using the booking-form rules. The
     * priority category is kept; its score is recomputed because it depends on age.
     */
    public OperationResult updatePatient(String id, String name, String phone, String email, String location,
                                         int age, String sex, String symptoms) {
        if (!session.isAdmin()) {
            return OperationResult.fail("Only staff can edit patient records.");
        }
        String error = validateDetails(name, phone, email, age, sex, symptoms);
        if (error != null) {
            return OperationResult.fail(error);
        }
        synchronized (data) {
            Patient p = isBlank(id) ? null : data.patients.get(id.trim());
            if (p == null) {
                return OperationResult.fail("Patient " + id + " was not found.");
            }
            String cleanEmail = email == null ? "" : email.trim();
            String cleanLocation = location == null ? "" : location.trim();
            String changes = describeChanges(p, name.trim(), phone.trim(), cleanEmail, cleanLocation, age,
                    sex, symptoms.trim());
            if (changes.isEmpty()) {
                return OperationResult.ok("No changes to save.");
            }
            ClinicDataManager.State before = data.captureState();
            p.updateDetails(name.trim(), phone.trim(), cleanEmail, cleanLocation, age, sex, symptoms.trim());
            p.setPriority(p.getPriorityCategory(), PriorityPolicy.score(p.getPriorityCategory(), age));
            queue.rebuild(data.appointments.values());
            boolean saved = data.commit(before, ClinicDataManager.Activity.of(
                    session.audit("UPDATE_PATIENT", "patient", p.getId(), changes)));
            return saved ? OperationResult.ok("Patient " + p.getId() + " updated.")
                    : OperationResult.fail("Patient was not saved. " + data.getLastPersistenceError());
        }
    }

    /**
     * Why a patient may not be deleted, or null when deletion is allowed. Deletion is allowed
     * only when the patient has no visit history and every appointment is cancelled, so
     * clinical history and active bookings are never removed.
     */
    public String deleteBlockReason(String id) {
        synchronized (data) {
            Patient p = isBlank(id) ? null : data.patients.get(id.trim());
            if (p == null) {
                return "Patient " + id + " was not found.";
            }
            if (p.getVisitHistoryHead() != null) {
                return p.getName() + " has visit history; clinical records cannot be deleted.";
            }
            for (Appointment a : data.appointments.values()) {
                if (a.getPatient().getId().equals(p.getId()) && !AppointmentStatus.CANCELLED.equals(a.getStatus())) {
                    return p.getName() + " has a " + a.getStatus() + " appointment (" + a.getId()
                            + "). Cancel it first.";
                }
            }
            return null;
        }
    }

    /** Deletes a patient and their cancelled appointments when {@link #deleteBlockReason} allows it (admin only). */
    public OperationResult deletePatient(String id) {
        if (!session.isAdmin()) {
            return OperationResult.fail("Only staff can delete patient records.");
        }
        synchronized (data) {
            String reason = deleteBlockReason(id);
            if (reason != null) {
                return OperationResult.fail(reason);
            }
            Patient p = data.patients.get(id.trim());
            ClinicDataManager.State before = data.captureState();
            List<String> removed = new ArrayList<>();
            data.appointments.values().removeIf(a -> {
                boolean match = a.getPatient().getId().equals(p.getId());
                if (match) {
                    removed.add(a.getId());
                }
                return match;
            });
            data.patients.remove(p.getId());
            queue.rebuild(data.appointments.values());
            boolean saved = data.commit(before, ClinicDataManager.Activity.of(session.audit(
                    "DELETE_PATIENT", "patient", p.getId(), p.getName() + " (" + p.getPhone() + ")"
                            + (removed.isEmpty() ? "" : "; cancelled appointments removed: " + removed))));
            return saved ? OperationResult.ok("Patient " + p.getId() + " deleted.")
                    : OperationResult.fail("Patient was not deleted. " + data.getLastPersistenceError());
        }
    }

    // ---------------------------------------------------------------- patient-facing tracker

    /**
     * Status tracker lookup: returns a patient's appointments only when BOTH the patient ID
     * (case-insensitive) and the registered phone number match. Phone numbers are normalized
     * (+63 / spacing) and compared in constant time.
     */
    public List<Appointment> appointmentsForPatient(String id, String phone) {
        if (isBlank(id) || isBlank(phone)) {
            return Collections.emptyList();
        }
        String wantedPhone = InputValidator.normalizePhone(phone);
        List<Appointment> result = new ArrayList<>();
        synchronized (data) {
            for (Appointment a : data.appointments.values()) {
                if (a.getPatient().getId().equalsIgnoreCase(id.trim())
                        && SecurityUtils.constantTimeEquals(
                                InputValidator.normalizePhone(a.getPatient().getPhone()), wantedPhone)) {
                    result.add(a);
                }
            }
        }
        return result;
    }

    /** Appointments of the patient bound to the current PATIENT session (empty otherwise). */
    public List<Appointment> appointmentsForCurrentSession() {
        String patientId = session.getAuthenticatedPatientId();
        if (session.getRole() != Role.PATIENT || isBlank(patientId)) {
            return Collections.emptyList();
        }
        List<Appointment> result = new ArrayList<>();
        synchronized (data) {
            for (Appointment a : data.appointments.values()) {
                if (a.getPatient().getId().equals(patientId)) {
                    result.add(a);
                }
            }
        }
        return result;
    }

    // ---------------------------------------------------------------- helpers

    /** Same rules as the booking form ({@link BookingValidator}); returns an error message or null. */
    static String validateDetails(String name, String phone, String email, int age, String sex, String symptoms) {
        if (!InputValidator.isValidPatientName(name)) {
            return "Enter a valid name (2-80 letters, spaces, periods, apostrophes or hyphens).";
        }
        if (!InputValidator.isValidPhone(phone)) {
            return "Enter a valid mobile number (09XXXXXXXXX or +639XXXXXXXXX).";
        }
        if (!InputValidator.isValidOptionalEmail(email == null ? "" : email.trim())) {
            return "Enter a valid email address or leave it blank.";
        }
        if (!InputValidator.isValidAge(age)) {
            return "Age must be between " + InputValidator.MIN_AGE + " and " + InputValidator.MAX_AGE + ".";
        }
        if (isBlank(sex) || "Select".equals(sex)) {
            return "Select the patient's sex.";
        }
        if (isBlank(symptoms)) {
            return "Symptoms / reason for visit is required.";
        }
        return null;
    }

    private static String describeChanges(Patient p, String name, String phone, String email, String location,
                                          int age, String sex, String symptoms) {
        StringBuilder sb = new StringBuilder();
        change(sb, "name", p.getName(), name);
        change(sb, "phone", p.getPhone(), phone);
        change(sb, "email", p.getEmail(), email);
        change(sb, "location", p.getLocation(), location);
        change(sb, "age", String.valueOf(p.getAge()), String.valueOf(age));
        change(sb, "sex", p.getSex(), sex);
        change(sb, "symptoms", p.getSymptoms(), symptoms);
        return sb.toString();
    }

    private static void change(StringBuilder sb, String field, String oldValue, String newValue) {
        String o = oldValue == null ? "" : oldValue;
        String n = newValue == null ? "" : newValue;
        if (!o.equals(n)) {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append(field).append(": '").append(o).append("' -> '").append(n).append('\'');
        }
    }

    private static int numberOf(String id) {
        try {
            return Integer.parseInt(id.substring(id.lastIndexOf('-') + 1));
        } catch (RuntimeException ex) {
            return Integer.MAX_VALUE;
        }
    }
}
