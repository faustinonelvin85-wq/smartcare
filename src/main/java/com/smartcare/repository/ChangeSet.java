package com.smartcare.repository;

import com.smartcare.model.Appointment;
import com.smartcare.model.AuditEntry;
import com.smartcare.model.Patient;
import com.smartcare.model.VisitNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The row-level difference produced by one user action, written by
 * {@link DataRepository#apply(ChangeSet)} in a single transaction.
 *
 * <p>Built by {@code com.smartcare.service.ChangeSetBuilder} by comparing the records before and
 * after the action. Mutable while it is being built; repositories only read it.</p>
 */
public final class ChangeSet {

    /** Visit-history change for one patient: remove the newest N rows, then append new visits. */
    public static final class VisitChange {
        private final String patientId;
        private final int removeNewest;
        private final List<VisitNode> appendOldestFirst;
        private final String appointmentId;
        private final Integer recordedBy;

        public VisitChange(String patientId, int removeNewest, List<VisitNode> appendOldestFirst,
                           String appointmentId, Integer recordedBy) {
            this.patientId = patientId;
            this.removeNewest = removeNewest;
            this.appendOldestFirst = List.copyOf(appendOldestFirst);
            this.appointmentId = appointmentId;
            this.recordedBy = recordedBy;
        }

        public String getPatientId() { return patientId; }
        public int getRemoveNewest() { return removeNewest; }
        public List<VisitNode> getAppendOldestFirst() { return appendOldestFirst; }
        /** Appointment completed in the same action (linked to the new visit rows), or null. */
        public String getAppointmentId() { return appointmentId; }
        public Integer getRecordedBy() { return recordedBy; }
    }

    /** A notification to create in the same transaction. */
    public record NotificationDraft(String type, String message, String appointmentId) {
    }

    private final List<Patient> insertedPatients = new ArrayList<>();
    private final List<Patient> updatedPatients = new ArrayList<>();
    private final List<String> deletedPatientIds = new ArrayList<>();
    private final List<Appointment> insertedAppointments = new ArrayList<>();
    private final List<Appointment> updatedAppointments = new ArrayList<>();
    private final List<String> deletedAppointmentIds = new ArrayList<>();
    private final List<VisitChange> visitChanges = new ArrayList<>();
    private final List<AuditEntry> auditEntries = new ArrayList<>();
    private final List<NotificationDraft> notifications = new ArrayList<>();
    private Integer nextPatientNumber;
    private Integer nextBookingNumber;

    public List<Patient> getInsertedPatients() { return Collections.unmodifiableList(insertedPatients); }
    public List<Patient> getUpdatedPatients() { return Collections.unmodifiableList(updatedPatients); }
    public List<String> getDeletedPatientIds() { return Collections.unmodifiableList(deletedPatientIds); }
    public List<Appointment> getInsertedAppointments() { return Collections.unmodifiableList(insertedAppointments); }
    public List<Appointment> getUpdatedAppointments() { return Collections.unmodifiableList(updatedAppointments); }
    public List<String> getDeletedAppointmentIds() { return Collections.unmodifiableList(deletedAppointmentIds); }
    public List<VisitChange> getVisitChanges() { return Collections.unmodifiableList(visitChanges); }
    public List<AuditEntry> getAuditEntries() { return Collections.unmodifiableList(auditEntries); }
    public List<NotificationDraft> getNotifications() { return Collections.unmodifiableList(notifications); }
    /** New "next patient number", or null when unchanged. */
    public Integer getNextPatientNumber() { return nextPatientNumber; }
    /** New "next booking number", or null when unchanged. */
    public Integer getNextBookingNumber() { return nextBookingNumber; }

    public ChangeSet insertPatient(Patient p) { insertedPatients.add(p); return this; }
    public ChangeSet updatePatient(Patient p) { updatedPatients.add(p); return this; }
    public ChangeSet deletePatient(String id) { deletedPatientIds.add(id); return this; }
    public ChangeSet insertAppointment(Appointment a) { insertedAppointments.add(a); return this; }
    public ChangeSet updateAppointment(Appointment a) { updatedAppointments.add(a); return this; }
    public ChangeSet deleteAppointment(String id) { deletedAppointmentIds.add(id); return this; }
    public ChangeSet visitChange(VisitChange v) { visitChanges.add(v); return this; }
    public ChangeSet audit(AuditEntry e) { if (e != null) { auditEntries.add(e); } return this; }
    public ChangeSet notify(NotificationDraft n) { if (n != null) { notifications.add(n); } return this; }
    public ChangeSet nextPatientNumber(Integer n) { nextPatientNumber = n; return this; }
    public ChangeSet nextBookingNumber(Integer n) { nextBookingNumber = n; return this; }

    /** True when no record rows change (audit/notification rows alone do not count). */
    public boolean hasNoRecordChanges() {
        return insertedPatients.isEmpty() && updatedPatients.isEmpty() && deletedPatientIds.isEmpty()
                && insertedAppointments.isEmpty() && updatedAppointments.isEmpty() && deletedAppointmentIds.isEmpty()
                && visitChanges.isEmpty() && nextPatientNumber == null && nextBookingNumber == null;
    }

    @Override
    public String toString() {
        return "ChangeSet[patients +" + insertedPatients.size() + " ~" + updatedPatients.size() + " -" + deletedPatientIds.size()
                + ", appointments +" + insertedAppointments.size() + " ~" + updatedAppointments.size()
                + " -" + deletedAppointmentIds.size() + ", visits " + visitChanges.size()
                + ", audit " + auditEntries.size() + ", notifications " + notifications.size() + "]";
    }
}
