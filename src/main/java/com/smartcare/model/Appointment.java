package com.smartcare.model;

import java.io.Serializable;
import java.time.LocalDate;

/**
 * Appointment domain entity.
 *
 * <p><b>Persistence compatibility:</b> serialized into {@code smartcare-data.bin}; keep the
 * package, class name, field names/types and {@link #serialVersionUID} unchanged.
 * The status is stored as a String (see {@link AppointmentStatus} for the valid values).</p>
 */
public class Appointment implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Default consultation type used when none is supplied. */
    public static final String DEFAULT_CONSULTATION_TYPE = "General consultation";

    private final String id;
    private Patient patient;
    private String doctor;
    private String time;
    private String consultationType;
    private LocalDate date;
    private String status;

    public Appointment(String id, Patient patient, String doctor, LocalDate date, String time, String status) {
        this(id, patient, doctor, date, time, DEFAULT_CONSULTATION_TYPE, status);
    }

    public Appointment(String id, Patient patient, String doctor, LocalDate date, String time,
                       String consultationType, String status) {
        this.id = id;
        this.patient = patient;
        this.doctor = doctor;
        this.date = date;
        this.time = time;
        this.consultationType = consultationType == null ? DEFAULT_CONSULTATION_TYPE : consultationType;
        this.status = status;
    }

    public String getId() { return id; }
    public Patient getPatient() { return patient; }
    public String getDoctor() { return doctor; }
    public String getTime() { return time; }
    public String getConsultationType() { return consultationType; }
    public LocalDate getDate() { return date; }
    public String getStatus() { return status; }

    public void setStatus(String status) { this.status = status; }

    /** Applies a staff reschedule (date, time, doctor and consultation type change together). */
    public void reschedule(LocalDate date, String time, String doctor, String consultationType) {
        this.date = date;
        this.time = time;
        this.doctor = doctor;
        this.consultationType = consultationType;
    }

    /** Returns a copy that references the given patient instance (used for undo snapshots). */
    public Appointment copyWithPatient(Patient patientCopy) {
        return new Appointment(id, patientCopy, doctor, date, time, consultationType, status);
    }
}
