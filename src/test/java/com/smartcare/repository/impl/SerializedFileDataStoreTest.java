package com.smartcare.repository.impl;

import static com.smartcare.TestData.appointment;
import static com.smartcare.TestData.patient;
import static com.smartcare.TestData.tomorrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcare.InMemoryRepositories;
import com.smartcare.config.ApplicationContext;
import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Appointment;
import com.smartcare.model.Patient;
import com.smartcare.model.Role;
import com.smartcare.repository.DataSnapshot;
import com.smartcare.util.PasswordHasher;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SerializedFileDataStoreTest {

    @TempDir
    Path tempDir;

    private DataSnapshot sample() {
        Patient p = patient("P-1001", "Maria Santos", "09171234567", "Routine", 30);
        Appointment a = appointment("SC-2001", p, "Dr. Santos", tomorrow(), "09:00 AM");
        return new DataSnapshot(List.of(a), Map.of(p.getId(), p), 1002, 2002);
    }

    @Test
    void missingFileLoadsAsEmpty() throws Exception {
        assertTrue(new SerializedFileDataStore(tempDir.resolve("none.bin").toString()).load().isEmpty());
    }

    @Test
    void saveThenLoadRoundTrips() throws Exception {
        SerializedFileDataStore store = new SerializedFileDataStore(tempDir.resolve("data.bin").toString());
        store.save(sample());
        DataSnapshot loaded = store.load().orElseThrow();
        assertEquals(1, loaded.getAppointments().size());
        assertEquals("Maria Santos", loaded.getAppointments().get(0).getPatient().getName());
        assertEquals(1002, loaded.getPatientSequence());
        assertEquals(2002, loaded.getBookingSequence());
    }

    @Test
    void secondSaveKeepsBackupAndCorruptPrimaryFallsBackToIt() throws Exception {
        SerializedFileDataStore store = new SerializedFileDataStore(tempDir.resolve("data.bin").toString());
        store.save(sample());
        store.save(sample());
        assertTrue(Files.exists(store.getBackupFile()));
        Files.writeString(store.getFile(), "corrupted");
        assertEquals(1, store.load().orElseThrow().getAppointments().size());
    }

    @Test
    void unreadableFilesRaiseDataAccessException() throws Exception {
        SerializedFileDataStore store = new SerializedFileDataStore(tempDir.resolve("data.bin").toString());
        Files.writeString(store.getFile(), "corrupted");
        assertThrows(DataAccessException.class, store::load);
    }

    /**
     * A data file written by the original (pre-refactoring) Smart Care V1.0 build must still be
     * readable and, once stored (as the migrator does), load into the services unchanged:
     * 3 appointments, one completed with a visit record, sequences preserved.
     */
    @Test
    void readsDataFileWrittenByOriginalV1Build() throws Exception {
        Path file = tempDir.resolve("smartcare-data.bin");
        try (InputStream in = getClass().getResourceAsStream("/legacy/smartcare-data-v1.0.bin")) {
            assertNotNull(in, "legacy test resource missing");
            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
        }
        DataSnapshot legacy = new SerializedFileDataStore(file.toString()).load().orElseThrow();
        InMemoryRepositories store = new InMemoryRepositories();
        store.seed(legacy);
        ApplicationContext ctx = new ApplicationContext(store.repositories(), new PasswordHasher(1_000));
        assertTrue(ctx.initialize());
        ctx.getSessionManager().setSession(Role.ADMIN, null);

        List<Appointment> all = ctx.getAppointmentService().allAppointments();
        assertEquals(3, all.size());
        Appointment completed = ctx.getAppointmentService().findAppointment("SC-2002");
        assertEquals("Completed", completed.getStatus());
        assertEquals("Jose Rizal", completed.getPatient().getName());
        assertNotNull(completed.getPatient().getVisitHistoryHead());
        Appointment rescheduled = ctx.getAppointmentService().findAppointment("SC-2001");
        assertEquals("Rescheduled", rescheduled.getStatus());
        assertEquals("Dr. Reyes", rescheduled.getDoctor());
        assertEquals("Follow-up", rescheduled.getConsultationType());
        assertEquals(List.of("P-1003", "P-1001"), ctx.getAppointmentService().waitingPatients().stream()
                .map(Patient::getId).toList());
        assertEquals("P-1004", ctx.getPatientService().nextPatientId());
        assertEquals("SC-2004", ctx.getAppointmentService().nextBookingId());
    }
}
