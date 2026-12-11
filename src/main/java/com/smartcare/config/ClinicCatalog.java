package com.smartcare.config;

import java.util.List;

/**
 * Clinic reference data shown in booking and reschedule forms.
 * Previously duplicated in BookingPanel and AppointmentsPanel.
 */
public final class ClinicCatalog {

    /** Doctors that can be booked. */
    public static final List<String> DOCTORS = List.of("Dr. Santos", "Dr. Reyes", "Dr. Cruz");

    /** Bookable time slots. */
    public static final List<String> TIME_SLOTS = List.of(
            "09:00 AM", "09:30 AM", "10:00 AM", "10:30 AM", "11:00 AM",
            "01:00 PM", "01:30 PM", "02:00 PM", "02:30 PM", "03:00 PM");

    private ClinicCatalog() {
    }
}
