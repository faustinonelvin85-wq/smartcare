package com.smartcare;

import com.smartcare.model.Appointment;
import com.smartcare.model.AppointmentStatus;
import com.smartcare.model.Patient;
import java.time.LocalDate;

/** Builders for fictional test records. */
public final class TestData {

    private TestData() {
    }

    public static Patient patient(String id, String name, String phone, String category, int age) {
        return new Patient(id, name, phone, "", "Brgy. Test", age, "Female", "Fever", category);
    }

    public static Appointment appointment(String id, Patient patient, String doctor, LocalDate date, String time) {
        return new Appointment(id, patient, doctor, date, time, AppointmentStatus.SCHEDULED);
    }

    public static LocalDate tomorrow() {
        return LocalDate.now().plusDays(1);
    }
}
