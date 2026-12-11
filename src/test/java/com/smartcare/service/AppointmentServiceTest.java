package com.smartcare.service;

import static com.smartcare.TestData.appointment;
import static com.smartcare.TestData.patient;
import static com.smartcare.TestData.tomorrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcare.InMemoryRepositories;
import com.smartcare.config.ApplicationContext;
import com.smartcare.model.Appointment;
import com.smartcare.model.AuditEntry;
import com.smartcare.model.DashboardStats;
import com.smartcare.model.Patient;
import com.smartcare.model.Role;
import com.smartcare.util.PasswordHasher;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Service tests against the in-memory repositories (same contract as MySQL). The same flows
 * run against a real MySQL server in {@code MySqlIntegrationTest}.
 */
class AppointmentServiceTest {

    private InMemoryRepositories store;
    private ApplicationContext context;
    private AppointmentService appointments;
    private PatientService patients;
    private ClinicDataManager data;

    @BeforeEach
    void setUp() {
        store = new InMemoryRepositories();
        context = new ApplicationContext(store.repositories(), new PasswordHasher(1_000));
        assertTrue(context.initialize());
        appointments = context.getAppointmentService();
        patients = context.getPatientService();
        data = context.getDataManager();
    }

    private void asAdmin() {
        context.getSessionManager().setSession(Role.ADMIN, null);
    }

    private Appointment book(String name, String phone, String category, int age, String time) {
        Patient p = patient(patients.nextPatientId(), name, phone, category, age);
        Appointment a = appointment(appointments.nextBookingId(), p, "Dr. Santos", tomorrow(), time);
        assertTrue(appointments.book(a), "booking should succeed");
        return a;
    }

    @Test
    void idsFollowV1Format() {
        assertEquals("P-1001", patients.nextPatientId());
        assertEquals("P-1002", patients.nextPatientId());
        assertEquals("SC-2001", appointments.nextBookingId());
    }

    @Test
    void bookingAssignsScoreQueuesPatientAndPersists() {
        Appointment a = book("Maria Santos", "09171234567", "pregnant", 25, "09:00 AM");
        assertEquals("Pregnant", a.getPatient().getPriorityCategory());
        assertEquals(45, a.getPatient().getPriorityScore());
        assertEquals(1, patients.patientCount());

        // "restart": a fresh context loads what was stored
        ApplicationContext reloaded = new ApplicationContext(store.repositories(), new PasswordHasher(1_000));
        assertTrue(reloaded.initialize());
        reloaded.getSessionManager().setSession(Role.ADMIN, null);
        assertEquals(1, reloaded.getAppointmentService().allAppointments().size());
        assertEquals("P-1002", reloaded.getPatientService().nextPatientId());
        assertEquals(1, reloaded.getAppointmentService().waitingPatients().size());
    }

    @Test
    void invalidBookingsAreRejected() {
        Patient badPhone = patient(patients.nextPatientId(), "Ana Cruz", "12345", "Routine", 30);
        assertFalse(appointments.book(appointment(appointments.nextBookingId(), badPhone, "Dr. Cruz", tomorrow(), "09:00 AM")));

        Patient badName = patient(patients.nextPatientId(), "4na", "09171234567", "Routine", 30);
        assertFalse(appointments.book(appointment(appointments.nextBookingId(), badName, "Dr. Cruz", tomorrow(), "09:00 AM")));

        Patient past = patient(patients.nextPatientId(), "Ana Cruz", "09171234567", "Routine", 30);
        assertFalse(appointments.book(appointment(appointments.nextBookingId(), past, "Dr. Cruz",
                LocalDate.now().minusDays(1), "09:00 AM")));

        Patient badCategory = patient(patients.nextPatientId(), "Ana Cruz", "09171234567", "VIP", 30);
        assertFalse(appointments.book(appointment(appointments.nextBookingId(), badCategory, "Dr. Cruz", tomorrow(), "09:00 AM")));

        assertEquals(0, patients.patientCount());
    }

    @Test
    void doubleBookingTheSameDoctorSlotIsRejected() {
        book("Maria Santos", "09171234567", "Routine", 30, "09:00 AM");
        Patient other = patient(patients.nextPatientId(), "Jose Cruz", "09181234567", "Routine", 30);
        assertFalse(appointments.book(appointment(appointments.nextBookingId(), other, "Dr. Santos", tomorrow(), "09:00 AM")));
    }

    @Test
    void patientSessionCannotUseStaffOperations() {
        Appointment a = book("Maria Santos", "09171234567", "Routine", 30, "09:00 AM");
        context.getSessionManager().setSession(Role.PATIENT, null);
        assertTrue(appointments.allAppointments().isEmpty());
        assertTrue(appointments.waitingPatients().isEmpty());
        assertNull(appointments.findAppointment(a.getId()));
        assertFalse(appointments.updateStatus(a.getId(), "Cancelled"));
        assertFalse(appointments.updatePriority(a.getId(), "Emergency"));
        assertNull(appointments.callNext());
        assertFalse(data.undo());
        assertTrue(context.getNotificationService().getNotifications().isEmpty());
        assertEquals(DashboardStats.empty().totalAppointments(),
                context.getMetricsService().dashboardStats().totalAppointments());
    }

    @Test
    void trackerRequiresMatchingIdAndPhone() {
        Appointment a = book("Maria Santos", "09171234567", "Routine", 30, "09:00 AM");
        String id = a.getPatient().getId();
        assertEquals(1, patients.appointmentsForPatient(id.toLowerCase(), "+63 917 123 4567").size());
        assertTrue(patients.appointmentsForPatient(id, "09999999999").isEmpty());
        assertTrue(patients.appointmentsForPatient("P-9999", "09171234567").isEmpty());
        assertTrue(patients.appointmentsForPatient(id, " ").isEmpty());
    }

    @Test
    void callNextServesHighestPriorityThenFifo() {
        book("Routine Rita", "09171234567", "Routine", 30, "09:00 AM");
        book("Emergency Emil", "09171234568", "Emergency", 30, "09:30 AM");
        book("Senior Sally", "09171234569", "Senior citizen", 70, "10:00 AM");
        asAdmin();
        List<String> order = appointments.waitingPatients().stream().map(Patient::getName).collect(Collectors.toList());
        assertEquals(List.of("Emergency Emil", "Senior Sally", "Routine Rita"), order);

        Patient first = appointments.callNext();
        assertEquals("Emergency Emil", first.getName());
        assertEquals("In Progress", appointments.findAppointment("SC-2002").getStatus());
        assertEquals("Senior Sally", appointments.callNext().getName());
        assertEquals("Routine Rita", appointments.callNext().getName());
        assertNull(appointments.callNext());
    }

    @Test
    void statusUpdatesFollowTransitionsAndRecordVisits() {
        Appointment a = book("Maria Santos", "09171234567", "Routine", 30, "09:00 AM");
        asAdmin();
        assertFalse(appointments.updateStatus(a.getId(), "Completed"), "Scheduled -> Completed is not allowed");
        assertTrue(appointments.updateStatus(a.getId(), "In Progress"));
        assertTrue(appointments.waitingPatients().isEmpty());
        assertTrue(appointments.updateStatus(a.getId(), "completed"));
        assertNotNull(a.getPatient().getVisitHistoryHead());
        assertFalse(appointments.updateStatus(a.getId(), "Completed"), "duplicate completion is rejected");
    }

    @Test
    void rescheduleAndPriorityChangesReorderQueue() {
        Appointment rita = book("Routine Rita", "09171234567", "Routine", 30, "09:00 AM");
        book("Urgent Uma", "09171234568", "Urgent", 30, "09:30 AM");
        asAdmin();
        assertFalse(appointments.reschedule(rita.getId(), tomorrow(), "09:30 AM", "Dr. Santos", "Follow-up"),
                "slot already taken");
        assertTrue(appointments.reschedule(rita.getId(), tomorrow().plusDays(1), "10:00 AM", "Dr. Reyes", "Follow-up"));
        assertEquals("Rescheduled", rita.getStatus());
        assertEquals("Dr. Reyes", rita.getDoctor());

        assertTrue(appointments.updatePriority(rita.getId(), "Emergency"));
        assertEquals(100, rita.getPatient().getPriorityScore());
        assertEquals("Routine Rita", appointments.waitingPatients().get(0).getName());
    }

    @Test
    void undoRestoresPreviousStateIncludingSequences() {
        Appointment a = book("Maria Santos", "09171234567", "Routine", 30, "09:00 AM");
        asAdmin();
        assertTrue(appointments.updatePriority(a.getId(), "Emergency"));
        assertTrue(data.undo());
        Appointment restored = appointments.findAppointment(a.getId());
        assertEquals("Routine", restored.getPatient().getPriorityCategory());
        assertEquals(10, restored.getPatient().getPriorityScore());

        assertTrue(data.undo(), "undo the booking itself");
        assertTrue(appointments.allAppointments().isEmpty());
        assertTrue(appointments.waitingPatients().isEmpty());
        assertFalse(data.undo(), "nothing left to undo");
    }

    @Test
    void notificationsAreRecordedForAdmin() {
        book("Maria Santos", "09171234567", "Routine", 30, "09:00 AM");
        asAdmin();
        NotificationService notifications = context.getNotificationService();
        assertEquals(1, notifications.unreadCount());
        assertEquals("New Booking", notifications.getNotifications().get(0).getType());
        assertTrue(notifications.markAllRead());
        assertEquals(0, notifications.unreadCount());
        assertTrue(notifications.clear());
        assertTrue(notifications.getNotifications().isEmpty());
    }

    @Test
    void dashboardStatsMatchV1Definitions() {
        Appointment a = book("Emergency Emil", "09171234567", "Emergency", 30, "09:00 AM");
        book("Routine Rita", "09171234568", "Routine", 30, "09:30 AM");
        asAdmin();
        appointments.reschedule(a.getId(), tomorrow(), "10:00 AM", "Dr. Santos", "Follow-up");
        DashboardStats s = context.getMetricsService().dashboardStats();
        assertEquals(2, s.totalAppointments());
        assertEquals(2, s.waiting());
        assertEquals(1, s.scheduledWaiting());
        assertEquals(1, s.activeEmergencies());
        assertEquals(0, s.highPriorityScheduled());
        assertEquals(0, s.completed());
        assertEquals(2, s.totalPatients());
    }

    @Test
    void failedSaveRollsBackTheChange() {
        InMemoryRepositories failing = new InMemoryRepositories();
        failing.failApplyWith("disk full");
        ApplicationContext ctx = new ApplicationContext(failing.repositories(), new PasswordHasher(1_000));
        assertTrue(ctx.initialize());
        PatientService ps = ctx.getPatientService();
        AppointmentService as = ctx.getAppointmentService();
        Patient p = patient(ps.nextPatientId(), "Maria Santos", "09171234567", "Routine", 30);
        assertFalse(as.book(appointment(as.nextBookingId(), p, "Dr. Santos", tomorrow(), "09:00 AM")));
        assertEquals(0, ps.patientCount());
        assertEquals("Could not save SmartCare data: disk full", ctx.getDataManager().getLastPersistenceError());
        ctx.getSessionManager().setSession(Role.ADMIN, null);
        assertTrue(as.waitingPatients().isEmpty());
        assertFalse(ctx.getDataManager().undo());
        assertEquals(0, failing.appointmentRowCount());
        assertTrue(ctx.getNotificationService().getNotifications().isEmpty(), "no notification for a failed save");
    }

    @Test
    void eachChangeWritesOnlyChangedRowsWithAuditAndNotification() {
        Appointment a = book("Maria Santos", "09171234567", "Routine", 30, "09:00 AM");
        book("Jose Cruz", "09181234567", "Urgent", 40, "09:30 AM");
        asAdmin();
        assertTrue(appointments.updateStatus(a.getId(), "In Progress"));
        assertEquals("In Progress", store.appointmentStatusRow(a.getId()));
        assertEquals("Scheduled", store.appointmentStatusRow("SC-2002"));
        List<AuditEntry> audit = store.auditEntries();
        AuditEntry last = audit.get(audit.size() - 1);
        assertEquals("UPDATE_STATUS", last.action());
        assertEquals(a.getId(), last.entityId());
        assertEquals("Scheduled -> In Progress", last.details());
        assertEquals("BOOK_APPOINTMENT", audit.get(0).action());
        assertEquals(3, context.getNotificationService().getNotifications().size());
    }

    @Test
    void completingRecordsVisitInTheStoreAndUndoRemovesIt() {
        Appointment a = book("Maria Santos", "09171234567", "Routine", 30, "09:00 AM");
        asAdmin();
        assertTrue(appointments.updateStatus(a.getId(), "In Progress"));
        assertTrue(appointments.updateStatus(a.getId(), "Completed"));
        assertEquals(1, store.visitRowCount(a.getPatient().getId()));
        assertTrue(data.undo());
        assertEquals(0, store.visitRowCount(a.getPatient().getId()));
        assertEquals("In Progress", store.appointmentStatusRow(a.getId()));
        assertEquals("UNDO", store.auditEntries().get(store.auditEntries().size() - 1).action());
    }

    @Test
    void idCountersPersistAcrossRestart() {
        book("Maria Santos", "09171234567", "Routine", 30, "09:00 AM");
        assertEquals("1002", store.setting("next_patient_number"));
        assertEquals("2002", store.setting("next_booking_number"));
        ApplicationContext reloaded = new ApplicationContext(store.repositories(), new PasswordHasher(1_000));
        assertTrue(reloaded.initialize());
        assertEquals("P-1002", reloaded.getPatientService().nextPatientId());
        assertEquals("SC-2002", reloaded.getAppointmentService().nextBookingId());
    }

    @Test
    void dashboardStatsFromStoreMatchLoadedRecordCalculation() {
        Appointment a = book("Emergency Emil", "09171234567", "Emergency", 30, "09:00 AM");
        book("Routine Rita", "09171234568", "Routine", 30, "09:30 AM");
        asAdmin();
        appointments.updateStatus(a.getId(), "In Progress");
        assertEquals(context.getMetricsService().loadedRecordStats(), context.getMetricsService().dashboardStats());
    }
}
