package com.smartcare.model;

import java.util.List;

/**
 * The appointment status values used throughout the application.
 *
 * <p>Statuses are persisted as plain strings inside {@link Appointment} (for compatibility
 * with existing data files), so this class exposes String constants rather than an enum.
 * Transition rules live in {@code com.smartcare.service.AppointmentStatusPolicy}.</p>
 */
public final class AppointmentStatus {

    public static final String SCHEDULED = "Scheduled";
    public static final String RESCHEDULED = "Rescheduled";
    public static final String IN_PROGRESS = "In Progress";
    public static final String COMPLETED = "Completed";
    public static final String CANCELLED = "Cancelled";

    /** All statuses in display order. */
    public static final List<String> ALL = List.of(SCHEDULED, RESCHEDULED, IN_PROGRESS, COMPLETED, CANCELLED);

    private AppointmentStatus() {
    }

    /** True for statuses that keep a patient in the waiting queue (Scheduled or Rescheduled). */
    public static boolean isActive(String status) {
        return SCHEDULED.equalsIgnoreCase(status) || RESCHEDULED.equalsIgnoreCase(status);
    }
}
