package com.smartcare.database;

import static com.smartcare.TestData.appointment;
import static com.smartcare.TestData.patient;
import static com.smartcare.TestData.tomorrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcare.config.ApplicationContext;
import com.smartcare.config.DatabaseConfig;
import com.smartcare.exception.DatabaseException;
import com.smartcare.exception.DatabaseException.Problem;
import com.smartcare.model.Appointment;
import com.smartcare.model.Notification;
import com.smartcare.model.Patient;
import com.smartcare.model.Role;
import com.smartcare.repository.ChangeSet;
import com.smartcare.repository.impl.JdbcClinicRepository;
import com.smartcare.service.AppointmentService;
import com.smartcare.service.AuthenticationService.LoginStatus;
import com.smartcare.service.PatientService;
import com.smartcare.util.PasswordHasher;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * Runs against a real MySQL 8 server. Enabled only when {@code SMARTCARE_TEST_DB_USER} is set.
 *
 * <p>Uses a separate database ({@code SMARTCARE_TEST_DB_NAME}, default {@code smartcare_test})
 * that is <b>dropped and recreated before every test</b>; it refuses to run against
 * {@code smartcare_db}. Optional: {@code SMARTCARE_TEST_DB_PASSWORD}, {@code _HOST}, {@code _PORT}.</p>
 */
@EnabledIfEnvironmentVariable(named = "SMARTCARE_TEST_DB_USER", matches = ".+")
class MySqlIntegrationTest {

    @TempDir
    Path tempDir;

    private DatabaseConfig config;
    private DatabaseConnection db;

    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? fallback : v;
    }

    @BeforeEach
    void freshDatabase() throws Exception {
        String name = env("SMARTCARE_TEST_DB_NAME", "smartcare_test");
        if (name.equalsIgnoreCase(DatabaseConfig.DEFAULT_DATABASE)) {
            throw new IllegalStateException("Refusing to run destructive tests against " + name);
        }
        config = new DatabaseConfig(env("SMARTCARE_TEST_DB_HOST", "localhost"),
                Integer.parseInt(env("SMARTCARE_TEST_DB_PORT", "3306")), name,
                System.getenv("SMARTCARE_TEST_DB_USER"), env("SMARTCARE_TEST_DB_PASSWORD", ""),
                DatabaseConfig.DEFAULT_PARAMS, true, "integration test");
        try (Connection c = DriverManager.getConnection(config.serverUrl(), config.getUser(), config.getPassword());
             Statement st = c.createStatement()) {
            st.executeUpdate("DROP DATABASE IF EXISTS `" + name + "`");
        }
        db = new DatabaseConnection(config);
        DatabaseInitializer.Result r = new DatabaseInitializer(db).initialize();
        assertTrue(r.isDatabaseCreated(), "the initializer creates the missing database");
    }

    @AfterEach
    void close() {
        db.close();
    }

    private ApplicationContext newContext() {
        // A new connection each time simulates an application restart.
        ApplicationContext ctx = new ApplicationContext(ApplicationContext.jdbcRepositories(new DatabaseConnection(config)),
                new PasswordHasher(1_000));
        assertTrue(ctx.initialize(), String.valueOf(ctx.getDataManager().getLastPersistenceError()));
        return ctx;
    }

    private long count(String sql) throws Exception {
        return db.query(c -> {
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
                rs.next();
                return rs.getLong(1);
            }
        }, "test count");
    }

    private static Appointment book(ApplicationContext ctx, String name, String phone, String category, int age,
                                    String doctor, String time) {
        PatientService ps = ctx.getPatientService();
        AppointmentService as = ctx.getAppointmentService();
        Patient p = patient(ps.nextPatientId(), name, phone, category, age);
        Appointment a = appointment(as.nextBookingId(), p, doctor, tomorrow(), time);
        assertTrue(as.book(a), "booking " + name + ": " + ctx.getDataManager().getLastPersistenceError());
        return a;
    }

    // ------------------------------------------------------------------ schema

    @Test
    void schemaAndSeedDataAreCreatedOnceAndRerunsChangeNothing() throws Exception {
        assertTrue(new DatabaseInitializer(db).missingTables().isEmpty());
        assertEquals(2, count("SELECT COUNT(*) FROM users"));
        assertEquals(3, count("SELECT COUNT(*) FROM doctors"));
        assertEquals(2, count("SELECT COUNT(*) FROM users WHERE must_change_password = 1"));
        DatabaseInitializer.Result again = new DatabaseInitializer(db).initialize();
        assertFalse(again.isDatabaseCreated());
        assertTrue(again.getTablesCreated().isEmpty());
        assertEquals(2, count("SELECT COUNT(*) FROM users"));
        assertEquals(1, count("SELECT COUNT(*) FROM information_schema.views WHERE table_schema = DATABASE() "
                + "AND table_name = 'v_appointment_details'"));
    }

    // ------------------------------------------------------------------ persistence and restart

    @Test
    void allAppointmentOperationsPersistAcrossRestart() throws Exception {
        ApplicationContext ctx = newContext();
        Appointment rita = book(ctx, "Routine Rita", "09171234567", "Routine", 30, "Dr. Santos", "09:00 AM");
        Appointment emil = book(ctx, "Emergency Emil", "09171234568", "Emergency", 30, "Dr. Santos", "09:30 AM");
        Appointment sally = book(ctx, "Senior Sally", "09171234569", "Senior citizen", 70, "Dr. Reyes", "10:00 AM");
        Appointment cara = book(ctx, "Cancel Cara", "09171234560", "Routine", 25, "Dr. Cruz", "01:00 PM");
        ctx.getSessionManager().setSession(Role.ADMIN, null);
        AppointmentService as = ctx.getAppointmentService();
        assertTrue(as.reschedule(rita.getId(), tomorrow().plusDays(1), "02:00 PM", "Dr. Cruz", "Follow-up"));
        assertTrue(as.updatePriority(rita.getId(), "Urgent"));
        assertTrue(as.updateStatus(cara.getId(), "Cancelled"));
        assertEquals("Emergency Emil", as.callNext().getName());
        assertTrue(as.updateStatus(emil.getId(), "Completed"));

        ApplicationContext restarted = newContext();
        restarted.getSessionManager().setSession(Role.ADMIN, null);
        AppointmentService as2 = restarted.getAppointmentService();
        assertEquals(4, as2.allAppointments().size());
        assertEquals(List.of(rita.getId(), emil.getId(), sally.getId(), cara.getId()),
                as2.allAppointments().stream().map(Appointment::getId).collect(Collectors.toList()), "booking order kept");
        Appointment r2 = as2.findAppointment(rita.getId());
        assertEquals("Rescheduled", r2.getStatus());
        assertEquals("Dr. Cruz", r2.getDoctor());
        assertEquals("02:00 PM", r2.getTime());
        assertEquals("Follow-up", r2.getConsultationType());
        assertEquals(75, r2.getPatient().getPriorityScore());
        assertEquals("Completed", as2.findAppointment(emil.getId()).getStatus());
        assertEquals("Cancelled", as2.findAppointment(cara.getId()).getStatus());
        assertNotNull(as2.findAppointment(emil.getId()).getPatient().getVisitHistoryHead(), "visit history restored");
        assertEquals(List.of("Routine Rita", "Senior Sally"),
                as2.waitingPatients().stream().map(Patient::getName).collect(Collectors.toList()), "queue rebuilt");
        assertEquals("P-1005", restarted.getPatientService().nextPatientId());
        assertEquals("SC-2005", as2.nextBookingId());
        assertEquals(sally.getPatient().getArrival(), as2.findAppointment(sally.getId()).getPatient().getArrival(),
                "arrival time (FIFO order) is preserved to the microsecond");

        assertEquals(1, count("SELECT COUNT(*) FROM visit_history WHERE appointment_id = '" + emil.getId() + "'"),
                "the visit row is linked to the completed appointment");
        assertEquals(4 + 5, count("SELECT COUNT(*) FROM audit_logs WHERE entity_type IN ('appointment','patient')"));
        assertEquals(4 + 5, restarted.getNotificationService().getNotifications().size(), "notifications persisted");
        assertEquals(4, count("SELECT COUNT(*) FROM v_appointment_details"));
        assertEquals(restarted.getMetricsService().loadedRecordStats(), restarted.getMetricsService().dashboardStats(),
                "SQL statistics match the in-memory calculation");
    }

    @Test
    void undoIsStoredInMySql() throws Exception {
        ApplicationContext ctx = newContext();
        Appointment a = book(ctx, "Maria Santos", "09171234567", "Routine", 30, "Dr. Santos", "09:00 AM");
        ctx.getSessionManager().setSession(Role.ADMIN, null);
        assertTrue(ctx.getAppointmentService().updateStatus(a.getId(), "In Progress"));
        assertTrue(ctx.getAppointmentService().updateStatus(a.getId(), "Completed"));
        assertEquals(1, count("SELECT COUNT(*) FROM visit_history"));
        assertTrue(ctx.getDataManager().undo());
        assertEquals(0, count("SELECT COUNT(*) FROM visit_history"));
        assertTrue(ctx.getDataManager().undo());
        assertTrue(ctx.getDataManager().undo(), "undo the booking itself");
        assertEquals(0, count("SELECT COUNT(*) FROM appointments"));
        assertEquals(0, count("SELECT COUNT(*) FROM patients"));
        assertEquals(3, count("SELECT COUNT(*) FROM audit_logs WHERE action = 'UNDO'"));
        assertEquals(1, count("SELECT COUNT(*) FROM notifications WHERE related_appointment_id IS NULL "
                + "AND notification_type = 'New Booking'"), "notification kept, link cleared by ON DELETE SET NULL");
    }

    // ------------------------------------------------------------------ patient CRUD

    @Test
    void patientUpdateSearchAndDeleteUseMySql() throws Exception {
        ApplicationContext ctx = newContext();
        Appointment a = book(ctx, "Maria Santos", "09171234567", "Routine", 30, "Dr. Santos", "09:00 AM");
        book(ctx, "Jose Cruz", "09181234567", "Routine", 40, "Dr. Santos", "09:30 AM");
        ctx.getSessionManager().setSession(Role.ADMIN, null);
        PatientService ps = ctx.getPatientService();
        String id = a.getPatient().getId();
        assertTrue(ps.updatePatient(id, "Maria S. Reyes", "+639171234567", "maria@example.com", "Brgy. Dos", 31,
                "Female", "Headache").success());
        try (Connection c = DriverManager.getConnection(config.jdbcUrl(), config.getUser(), config.getPassword());
             PreparedStatement st = c.prepareStatement("SELECT full_name, email, symptoms FROM patients WHERE patient_id = ?")) {
            st.setString(1, id);
            try (ResultSet rs = st.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("Maria S. Reyes", rs.getString(1));
                assertEquals("maria@example.com", rs.getString(2));
                assertEquals("Headache", rs.getString(3));
            }
        }
        assertEquals(List.of(id), ps.searchPatients("reyes").stream().map(Patient::getId).collect(Collectors.toList()));
        assertEquals(1, ps.searchPatients("0918123").size());
        assertTrue(ps.searchPatients("%").isEmpty(), "LIKE wildcards in user input are matched literally");

        assertFalse(ps.deletePatient(id).success(), "active appointment blocks deletion");
        assertTrue(ctx.getAppointmentService().updateStatus(a.getId(), "Cancelled"));
        assertTrue(ps.deletePatient(id).success());
        assertEquals(0, count("SELECT COUNT(*) FROM patients WHERE patient_id = '" + id + "'"));
        assertEquals(0, count("SELECT COUNT(*) FROM appointments WHERE appointment_id = '" + a.getId() + "'"));
        assertEquals(1, count("SELECT COUNT(*) FROM audit_logs WHERE action = 'DELETE_PATIENT'"));
    }

    // ------------------------------------------------------------------ integrity and rollback

    @Test
    void databaseRejectsDoubleBookingEvenWhenJavaCheckIsBypassed() throws Exception {
        Patient p1 = patient("P-5001", "Ana Cruz", "09171234567", "Routine", 30);
        Patient p2 = patient("P-5002", "Ben Cruz", "09171234568", "Routine", 30);
        ChangeSet cs = new ChangeSet().insertPatient(p1).insertPatient(p2)
                .insertAppointment(appointment("SC-6001", p1, "Dr. Santos", tomorrow(), "09:00 AM"))
                .insertAppointment(appointment("SC-6002", p2, "Dr. Santos", tomorrow(), "09:00 AM"));
        DatabaseException ex = assertThrows(DatabaseException.class, () -> new JdbcClinicRepository(db).apply(cs));
        assertEquals(Problem.CONSTRAINT_VIOLATION, ex.getProblem(), ex.getMessage());
        assertEquals(0, count("SELECT COUNT(*) FROM patients"), "the whole transaction was rolled back");

        // a cancelled booking frees the slot
        Appointment cancelled = appointment("SC-6001", p1, "Dr. Santos", tomorrow(), "09:00 AM");
        cancelled.setStatus("Cancelled");
        new JdbcClinicRepository(db).apply(new ChangeSet().insertPatient(p1).insertPatient(p2).insertAppointment(cancelled)
                .insertAppointment(appointment("SC-6002", p2, "Dr. Santos", tomorrow(), "09:00 AM")));
        assertEquals(2, count("SELECT COUNT(*) FROM appointments"));
    }

    @Test
    void failedTransactionLeavesNoPartialRowsInDatabaseOrMemory() throws Exception {
        ApplicationContext ctx = newContext();
        PatientService ps = ctx.getPatientService();
        AppointmentService as = ctx.getAppointmentService();
        // passes the Java validation but exceeds VARCHAR(1000) in MySQL, so the INSERT fails mid-transaction
        Patient p = new Patient(ps.nextPatientId(), "Long Symptoms", "09171234567", "", "Brgy", 30, "Female",
                "x".repeat(1001), "Routine");
        assertFalse(as.book(appointment(as.nextBookingId(), p, "Dr. Santos", tomorrow(), "09:00 AM")));
        assertTrue(ctx.getDataManager().getLastPersistenceError().contains("Could not save SmartCare data"));
        assertEquals(0, count("SELECT COUNT(*) FROM patients"));
        assertEquals(0, count("SELECT COUNT(*) FROM appointments"));
        assertEquals(0, count("SELECT COUNT(*) FROM notifications"));
        assertEquals(0, count("SELECT COUNT(*) FROM audit_logs WHERE action = 'BOOK_APPOINTMENT'"));
        assertEquals(0, ps.patientCount(), "memory rolled back too");

        // a later valid booking works normally on the same connection
        book(ctx, "Maria Santos", "09171234567", "Routine", 30, "Dr. Santos", "09:00 AM");
        assertEquals(1, count("SELECT COUNT(*) FROM appointments"));
    }

    // ------------------------------------------------------------------ authentication

    @Test
    void authenticationUsesHashedPasswordsAndLockout() throws Exception {
        ApplicationContext ctx = new ApplicationContext(ApplicationContext.jdbcRepositories(db)); // production hasher
        var auth = ctx.getAuthenticationService();
        assertEquals(LoginStatus.PASSWORD_CHANGE_REQUIRED, auth.authenticate(true, "ADMIN", "admin123".toCharArray()).status());
        assertNull(auth.changePassword("admin123".toCharArray(), "RhuStaff2026".toCharArray()));
        assertTrue(ctx.getSessionManager().isAdmin());
        db.query(c -> {
            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(
                    "SELECT password_hash, password_salt, hash_iterations, must_change_password FROM users WHERE username = 'admin'")) {
                rs.next();
                assertNotEquals("RhuStaff2026", rs.getString(1));
                assertFalse(rs.getString(1).contains("RhuStaff2026"));
                assertEquals(24, rs.getString(2).length(), "16-byte Base64 salt");
                assertEquals(PasswordHasher.DEFAULT_ITERATIONS, rs.getInt(3));
                assertFalse(rs.getBoolean(4));
            }
            return null;
        }, "test");
        auth.logout();
        assertEquals(LoginStatus.SUCCESS, auth.authenticate(true, "admin", "RhuStaff2026".toCharArray()).status());
        auth.logout();
        for (int i = 0; i < 4; i++) {
            assertEquals(LoginStatus.INVALID_CREDENTIALS, auth.authenticate(true, "admin", "wrong".toCharArray()).status());
        }
        assertEquals(LoginStatus.LOCKED, auth.authenticate(true, "admin", "wrong".toCharArray()).status());
        assertEquals(LoginStatus.LOCKED, auth.authenticate(true, "admin", "RhuStaff2026".toCharArray()).status());
        assertEquals(1, count("SELECT COUNT(*) FROM users WHERE username = 'admin' AND locked_until > NOW()"));
        assertTrue(count("SELECT COUNT(*) FROM audit_logs WHERE action IN ('LOGIN','LOGIN_FAILED','ACCOUNT_LOCKED',"
                + "'PASSWORD_CHANGE','LOGOUT')") >= 8);
    }

    // ------------------------------------------------------------------ notifications

    @Test
    void notificationsAreStoredReadArchivedAndDeleted() throws Exception {
        ApplicationContext ctx = newContext();
        book(ctx, "Maria Santos", "09171234567", "Routine", 30, "Dr. Santos", "09:00 AM");
        book(ctx, "Jose Cruz", "09181234567", "Routine", 40, "Dr. Santos", "09:30 AM");
        ctx.getSessionManager().setSession(Role.ADMIN, null);
        var ns = ctx.getNotificationService();
        assertTrue(ns.add("System", "Stand-alone notice"));
        List<Notification> inbox = ns.getNotifications();
        assertEquals(3, inbox.size());
        assertEquals("Stand-alone notice", inbox.get(0).getMessage(), "newest first");
        assertTrue(inbox.get(0).getId().startsWith("NOTIF-"));
        assertTrue(ns.markRead(inbox.get(0).getId()));
        assertEquals(2, ns.unreadCount());
        assertTrue(ns.delete(inbox.get(1).getId()));

        ApplicationContext restarted = newContext();
        restarted.getSessionManager().setSession(Role.ADMIN, null);
        var ns2 = restarted.getNotificationService();
        assertEquals(2, ns2.getNotifications().size());
        assertEquals(1, ns2.unreadCount());
        assertTrue(ns2.clear());
        assertTrue(ns2.getNotifications().isEmpty());
        assertEquals(2, count("SELECT COUNT(*) FROM notifications WHERE is_archived = 1"), "archived, not deleted");
    }

    // ------------------------------------------------------------------ legacy migration

    private Path legacyFile() throws Exception {
        Path file = tempDir.resolve("smartcare-data.bin");
        try (InputStream in = getClass().getResourceAsStream("/legacy/smartcare-data-v1.0.bin")) {
            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
        }
        return file;
    }

    @Test
    void legacyFileIsMigratedOnceWithIdsAndHistoryPreserved() throws Exception {
        Path file = legacyFile();
        String shaBefore = LegacyDataMigrator.sha256(file);
        LegacyDataMigrator migrator = new LegacyDataMigrator(db, tempDir.resolve("logs"));
        LegacyDataMigrator.Report report = migrator.migrateIfPresent(file);
        assertEquals(LegacyDataMigrator.Status.MIGRATED, report.getStatus(), String.join("\n", report.getLog()));
        assertEquals(3, report.getAppointments());
        assertEquals(3, report.getPatients());
        assertEquals(1, report.getVisits());
        assertTrue(Files.exists(report.getBackup()), "backup copy written");
        assertTrue(Files.exists(report.getLogFile()), "migration log written");
        assertEquals(shaBefore, LegacyDataMigrator.sha256(file), "original file untouched");

        assertEquals(LegacyDataMigrator.Status.ALREADY_MIGRATED, migrator.migrateIfPresent(file).getStatus());
        assertEquals(3, count("SELECT COUNT(*) FROM appointments"), "no duplicates on the second run");
        assertEquals(1, count("SELECT COUNT(*) FROM migration_history"));

        ApplicationContext ctx = newContext();
        ctx.getSessionManager().setSession(Role.ADMIN, null);
        AppointmentService as = ctx.getAppointmentService();
        Appointment completed = as.findAppointment("SC-2002");
        assertEquals("Completed", completed.getStatus());
        assertEquals("Jose Rizal", completed.getPatient().getName());
        assertNotNull(completed.getPatient().getVisitHistoryHead());
        Appointment rescheduled = as.findAppointment("SC-2001");
        assertEquals("Rescheduled", rescheduled.getStatus());
        assertEquals("Dr. Reyes", rescheduled.getDoctor());
        assertEquals("Follow-up", rescheduled.getConsultationType());
        assertEquals(List.of("P-1003", "P-1001"), as.waitingPatients().stream().map(Patient::getId).toList());
        assertEquals("P-1004", ctx.getPatientService().nextPatientId());
        assertEquals("SC-2004", as.nextBookingId());
    }

    @Test
    void migrationIsRolledBackWhenIdsAlreadyExist() throws Exception {
        ApplicationContext ctx = newContext();
        book(ctx, "Already Here", "09171234567", "Routine", 30, "Dr. Cruz", "03:00 PM"); // takes P-1001 / SC-2001
        LegacyDataMigrator.Report report = new LegacyDataMigrator(db, tempDir.resolve("logs")).migrateIfPresent(legacyFile());
        assertEquals(LegacyDataMigrator.Status.FAILED, report.getStatus());
        assertTrue(String.join("\n", report.getLog()).contains("Already in MySQL: patient P-1001"));
        assertEquals(1, count("SELECT COUNT(*) FROM appointments"), "nothing was imported");
        assertEquals(0, count("SELECT COUNT(*) FROM migration_history"));
    }

    // ------------------------------------------------------------------ diagnostics against the real server

    @Test
    void wrongPasswordAndMissingDatabaseAreExplained() {
        DatabaseConfig wrongPassword = new DatabaseConfig(config.getHost(), config.getPort(), config.getDatabase(),
                config.getUser(), config.getPassword() + "-wrong", config.getParams(), false, "test");
        DatabaseException denied;
        try (var dbConn = new DatabaseConnection(wrongPassword)) {
            denied = assertThrows(DatabaseException.class, dbConn::verify);
        }
        assertEquals(Problem.ACCESS_DENIED, denied.getProblem(), denied.describe());

        DatabaseConfig missingDb = new DatabaseConfig(config.getHost(), config.getPort(), "smartcare_missing_db",
                config.getUser(), config.getPassword(), config.getParams(), false, "test");
        DatabaseException unknown;
        try (var dbConn = new DatabaseConnection(missingDb)) {
            unknown = assertThrows(DatabaseException.class, () -> new DatabaseInitializer(dbConn).initialize());
        }
        assertTrue(unknown.getProblem() == Problem.UNKNOWN_DATABASE || unknown.getProblem() == Problem.PERMISSION_DENIED,
                unknown.describe());
    }
}
