package com.smartcare.service;

import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Appointment;
import com.smartcare.model.AppointmentStatus;
import com.smartcare.model.DashboardStats;
import com.smartcare.model.PriorityCategory;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Dashboard statistics. The numbers come from SQL COUNT queries in MySQL; if the database cannot
 * answer, the same figures are calculated from the loaded records ({@link #calculate}), which use
 * identical definitions. Admin only: other sessions receive {@link DashboardStats#empty()}.
 */
public class MetricsService {

    /** Priority score at or above which an appointment counts as high priority. */
    public static final int HIGH_PRIORITY_SCORE = DashboardStats.HIGH_PRIORITY_SCORE;

    private final AppointmentService appointments;
    private final PatientService patients;
    private final ClinicDataManager data;
    private final SessionManager session;

    public MetricsService(AppointmentService appointments, PatientService patients,
                          ClinicDataManager data, SessionManager session) {
        this.appointments = Objects.requireNonNull(appointments);
        this.patients = Objects.requireNonNull(patients);
        this.data = Objects.requireNonNull(data);
        this.session = Objects.requireNonNull(session);
    }

    /** Current statistics for the admin dashboard (from MySQL). */
    public DashboardStats dashboardStats() {
        if (!session.isAdmin()) {
            return DashboardStats.empty();
        }
        try {
            return data.repository().dashboardStats(LocalDate.now());
        } catch (DataAccessException ex) {
            System.err.println("Dashboard statistics calculated from loaded records: " + ex.getMessage());
            return loadedRecordStats();
        }
    }

    /** The same statistics calculated from the in-memory records (admin only). */
    public DashboardStats loadedRecordStats() {
        if (!session.isAdmin()) {
            return DashboardStats.empty();
        }
        List<Appointment> all = appointments.allAppointments();
        return calculate(all, patients.patientCount(), LocalDate.now());
    }

    /** Pure calculation over a list of appointments (exposed for testing). */
    public static DashboardStats calculate(List<Appointment> all, int patientCount, LocalDate today) {
        long todayCount = 0;
        long waiting = 0;
        long scheduled = 0;
        long completed = 0;
        long emergencies = 0;
        long highPriorityScheduled = 0;
        for (Appointment a : all) {
            String status = a.getStatus();
            boolean active = AppointmentStatus.isActive(status);
            if (today.equals(a.getDate())) {
                todayCount++;
            }
            if (active) {
                waiting++;
            }
            if (AppointmentStatus.SCHEDULED.equals(status)) {
                scheduled++;
                if (a.getPatient() != null && a.getPatient().getPriorityScore() >= HIGH_PRIORITY_SCORE) {
                    highPriorityScheduled++;
                }
            }
            if (AppointmentStatus.COMPLETED.equals(status)) {
                completed++;
            }
            if (active && a.getPatient() != null
                    && PriorityCategory.EMERGENCY.equals(a.getPatient().getPriorityCategory())) {
                emergencies++;
            }
        }
        return new DashboardStats(all.size(), todayCount, waiting, scheduled, completed,
                emergencies, highPriorityScheduled, patientCount);
    }
}
