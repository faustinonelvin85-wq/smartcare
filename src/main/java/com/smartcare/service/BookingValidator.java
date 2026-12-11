package com.smartcare.service;

import static com.smartcare.util.InputValidator.isBlank;

import com.smartcare.model.Appointment;
import com.smartcare.model.AppointmentStatus;
import com.smartcare.model.Patient;
import com.smartcare.util.InputValidator;

import java.time.LocalDate;

/**
 * Authoritative field validation for a new booking. The booking form performs the same
 * checks for user feedback, but the service never relies on the UI having done so.
 */
public final class BookingValidator {

    private BookingValidator() {
    }

    /**
     * True when the appointment and its patient have every required field in a valid
     * format, the date is today or later, and the status is "Scheduled".
     * (Duplicate-ID and slot-conflict checks need the record store and are done by
     * {@link AppointmentService}.)
     */
    public static boolean isValidNewBooking(Appointment a) {
        if (a == null || a.getPatient() == null) {
            return false;
        }
        Patient p = a.getPatient();
        return !isBlank(a.getId())
                && !isBlank(p.getId())
                && !isBlank(p.getName())
                && InputValidator.isValidPatientName(p.getName())
                && InputValidator.isValidPhone(p.getPhone())
                && InputValidator.isValidOptionalEmail(p.getEmail())
                && InputValidator.isValidAge(p.getAge())
                && !isBlank(p.getSymptoms())
                && !isBlank(p.getSex())
                && a.getDate() != null
                && !a.getDate().isBefore(LocalDate.now())
                && !isBlank(a.getTime())
                && !isBlank(a.getDoctor())
                && !isBlank(a.getConsultationType())
                && AppointmentStatus.SCHEDULED.equals(a.getStatus());
    }
}
