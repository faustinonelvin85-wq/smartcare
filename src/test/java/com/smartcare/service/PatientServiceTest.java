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
import com.smartcare.model.Patient;
import com.smartcare.model.Role;
import com.smartcare.util.PasswordHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PatientServiceTest {

    private InMemoryRepositories store;
    private ApplicationContext context;
    private PatientService patients;
    private AppointmentService appointments;

    @BeforeEach
    void setUp() {
        store = new InMemoryRepositories();
        context = new ApplicationContext(store.repositories(), new PasswordHasher(1_000));
        context.initialize();
        patients = context.getPatientService();
        appointments = context.getAppointmentService();
    }

    private Appointment book(String name, String phone, String category, int age, String time) {
        Patient p = patient(patients.nextPatientId(), name, phone, category, age);
        Appointment a = appointment(appointments.nextBookingId(), p, "Dr. Reyes", tomorrow(), time);
        assertTrue(appointments.book(a));
        return a;
    }

    @Test
    void staffCanViewSearchAndUpdatePatients() {
        Appointment a = book("Maria Santos", "09171234567", "Routine", 30, "09:00 AM");
        book("Jose Cruz", "09181234567", "Urgent", 40, "09:30 AM");
        assertTrue(patients.allPatients().isEmpty(), "guest sees nothing");
        context.getSessionManager().setSession(Role.ADMIN, null);
        assertEquals(2, patients.allPatients().size());
        assertEquals("Maria Santos", patients.searchPatients("maria").get(0).getName());
        assertEquals(1, patients.searchPatients("0918").size());

        String id = a.getPatient().getId();
        assertFalse(patients.updatePatient(id, "4na", "09171234567", "", "Brgy", 30, "Female", "Fever").success());
        OperationResult r = patients.updatePatient(id, "Maria Santos-Reyes", "09171234567", "maria@example.com",
                "Brgy. Uno", 65, "Female", "Cough");
        assertTrue(r.success(), r.message());
        Patient p = patients.findPatient(id);
        assertEquals("Maria Santos-Reyes", p.getName());
        assertEquals(40, p.getPriorityScore(), "Routine at 65 is scored as senior");
        assertEquals("Maria Santos-Reyes", appointments.waitingPatients().get(1).getName());

        ApplicationContext reloaded = new ApplicationContext(store.repositories(), new PasswordHasher(1_000));
        reloaded.initialize();
        reloaded.getSessionManager().setSession(Role.ADMIN, null);
        assertEquals("Cough", reloaded.getPatientService().findPatient(id).getSymptoms());
    }

    @Test
    void deleteIsOnlyAllowedWithoutActiveAppointmentsOrHistory() {
        Appointment a = book("Maria Santos", "09171234567", "Routine", 30, "09:00 AM");
        Appointment b = book("Jose Cruz", "09181234567", "Routine", 40, "09:30 AM");
        context.getSessionManager().setSession(Role.ADMIN, null);
        String maria = a.getPatient().getId();
        assertNotNull(patients.deleteBlockReason(maria));
        assertFalse(patients.deletePatient(maria).success());

        assertTrue(appointments.updateStatus(a.getId(), "Cancelled"));
        assertNull(patients.deleteBlockReason(maria));
        assertTrue(patients.deletePatient(maria).success());
        assertNull(patients.findPatient(maria));
        assertEquals(1, store.patientRowCount());
        assertEquals(1, store.appointmentRowCount());

        assertTrue(appointments.updateStatus(b.getId(), "In Progress"));
        assertTrue(appointments.updateStatus(b.getId(), "Completed"));
        assertEquals(1, patients.visitHistory(b.getPatient().getId()).size());
        assertEquals(1, patients.allVisits().size());
        assertTrue(patients.deleteBlockReason(b.getPatient().getId()).contains("visit history"));
    }
}
