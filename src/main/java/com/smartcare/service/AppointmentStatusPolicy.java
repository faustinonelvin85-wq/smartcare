package com.smartcare.service;

import static com.smartcare.model.AppointmentStatus.CANCELLED;
import static com.smartcare.model.AppointmentStatus.COMPLETED;
import static com.smartcare.model.AppointmentStatus.IN_PROGRESS;
import static com.smartcare.model.AppointmentStatus.RESCHEDULED;
import static com.smartcare.model.AppointmentStatus.SCHEDULED;

import com.smartcare.model.AppointmentStatus;

import java.util.Objects;

/**
 * Appointment status rules.
 *
 * <pre>
 * Scheduled / Rescheduled  ->  In Progress | Cancelled | Rescheduled
 * In Progress              ->  Completed | Cancelled
 * Completed / Cancelled    ->  (final)
 * </pre>
 */
public final class AppointmentStatusPolicy {

    private AppointmentStatusPolicy() {
    }

    /** Returns the canonical spelling of a status (case-insensitive), or null if unknown. */
    public static String canonical(String status) {
        if (status == null) {
            return null;
        }
        for (String valid : AppointmentStatus.ALL) {
            if (valid.equalsIgnoreCase(status.trim())) {
                return valid;
            }
        }
        return null;
    }

    /** True when moving from {@code current} to {@code next} is allowed. */
    public static boolean isValidTransition(String current, String next) {
        if (current == null || Objects.equals(current, next)) {
            return false;
        }
        switch (current) {
            case SCHEDULED:
            case RESCHEDULED:
                return IN_PROGRESS.equals(next) || CANCELLED.equals(next) || RESCHEDULED.equals(next);
            case IN_PROGRESS:
                return COMPLETED.equals(next) || CANCELLED.equals(next);
            default:
                return false;
        }
    }
}
