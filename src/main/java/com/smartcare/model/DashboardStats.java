package com.smartcare.model;

/**
 * Read-only dashboard statistics computed by {@code com.smartcare.service.MetricsService}.
 *
 * @param totalAppointments    all appointments on record
 * @param appointmentsToday    appointments whose date is today
 * @param waiting              active appointments (Scheduled or Rescheduled)
 * @param scheduledWaiting     appointments with status exactly "Scheduled"
 * @param completed            completed appointments
 * @param activeEmergencies    active appointments whose patient category is Emergency
 * @param highPriorityScheduled "Scheduled" appointments with priority score of 75 or more
 * @param totalPatients        registered patients
 */
public record DashboardStats(
        long totalAppointments,
        long appointmentsToday,
        long waiting,
        long scheduledWaiting,
        long completed,
        long activeEmergencies,
        long highPriorityScheduled,
        int totalPatients) {

    /** Priority score at or above which a Scheduled appointment counts as high priority. */
    public static final int HIGH_PRIORITY_SCORE = 75;

    /** Statistics with every value zero (used when the session may not see the data). */
    public static DashboardStats empty() {
        return new DashboardStats(0, 0, 0, 0, 0, 0, 0, 0);
    }
}
