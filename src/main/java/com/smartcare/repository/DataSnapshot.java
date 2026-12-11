package com.smartcare.repository;

import com.smartcare.model.Appointment;
import com.smartcare.model.Patient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything the application persists: appointments, the patient table and the two
 * ID sequences. Immutable container; the collections are copied on construction.
 * (Formerly the nested class {@code DataStore.Snapshot}.)
 */
public final class DataSnapshot {

    private final List<Appointment> appointments;
    private final Map<String, Patient> patients;
    private final int patientSequence;
    private final int bookingSequence;

    public DataSnapshot(List<Appointment> appointments, Map<String, Patient> patients,
                        int patientSequence, int bookingSequence) {
        this.appointments = Collections.unmodifiableList(new ArrayList<>(appointments));
        this.patients = Collections.unmodifiableMap(new HashMap<>(patients));
        this.patientSequence = patientSequence;
        this.bookingSequence = bookingSequence;
    }

    public List<Appointment> getAppointments() { return appointments; }
    public Map<String, Patient> getPatients() { return patients; }
    public int getPatientSequence() { return patientSequence; }
    public int getBookingSequence() { return bookingSequence; }
}
