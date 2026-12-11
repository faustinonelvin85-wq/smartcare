package com.smartcare.database;

import com.smartcare.config.AppConfig;
import com.smartcare.config.DatabaseConfig;
import com.smartcare.exception.DataAccessException;
import com.smartcare.exception.DatabaseException;
import com.smartcare.model.Appointment;
import com.smartcare.model.AppointmentStatus;
import com.smartcare.model.AuditEntry;
import com.smartcare.model.Patient;
import com.smartcare.model.VisitNode;
import com.smartcare.repository.ChangeSet;
import com.smartcare.repository.DataSnapshot;
import com.smartcare.repository.impl.JdbcClinicRepository;
import com.smartcare.repository.impl.SerializedFileDataStore;
import com.smartcare.service.AppointmentStatusPolicy;
import com.smartcare.service.PriorityPolicy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Imports a Smart Care V1.0 data file ({@code smartcare-data.bin}) into MySQL.
 *
 * <ul>
 *   <li>The file is read with {@link SerializedFileDataStore} (same allow-list and {@code .bak}
 *       fallback as V1.0). The original file is <b>never modified or deleted</b>; a timestamped
 *       backup copy is made before anything is written.</li>
 *   <li>Patient IDs, booking IDs, statuses, priority data, arrival times, visit histories and
 *       the next-ID counters are preserved.</li>
 *   <li>Everything is validated first; then all rows are inserted in <b>one transaction</b>. If
 *       any record would clash with data already in MySQL, or any insert fails, the transaction
 *       is rolled back and nothing is imported.</li>
 *   <li>After inserting, the rows are read back and counted inside the same transaction; a
 *       mismatch rolls everything back.</li>
 *   <li>The SHA-256 of the file is stored in {@code migration_history}, so the same file is never
 *       imported twice.</li>
 *   <li>A log is printed and written to {@code logs/migration-<time>.log}.</li>
 * </ul>
 *
 * <p>Run automatically at start-up when {@link AppConfig#DATA_FILE} exists in the working
 * directory, or by hand: {@code java -cp <classpath> com.smartcare.database.LegacyDataMigrator [file]}.</p>
 */
public class LegacyDataMigrator {

    /** Result kinds. */
    public enum Status { NO_FILE, ALREADY_MIGRATED, MIGRATED, FAILED }

    /** What happened. */
    public static final class Report {
        private final Status status;
        private final Path source;
        private final Path backup;
        private final Path logFile;
        private final int patients;
        private final int appointments;
        private final int visits;
        private final List<String> log;

        Report(Status status, Path source, Path backup, Path logFile, int patients, int appointments, int visits,
               List<String> log) {
            this.status = status;
            this.source = source;
            this.backup = backup;
            this.logFile = logFile;
            this.patients = patients;
            this.appointments = appointments;
            this.visits = visits;
            this.log = List.copyOf(log);
        }

        public Status getStatus() { return status; }
        public Path getSource() { return source; }
        public Path getBackup() { return backup; }
        public Path getLogFile() { return logFile; }
        public int getPatients() { return patients; }
        public int getAppointments() { return appointments; }
        public int getVisits() { return visits; }
        public List<String> getLog() { return log; }

        /** One-paragraph summary for dialogs. */
        public String summary() {
            switch (status) {
                case MIGRATED:
                    return "Imported " + patients + " patients, " + appointments + " appointments and " + visits
                            + " visit records from " + source.getFileName() + " into MySQL.\nThe original file was kept; "
                            + "a backup copy was saved as " + (backup == null ? "-" : backup.getFileName()) + ".";
                case ALREADY_MIGRATED:
                    return source.getFileName() + " was already imported earlier; nothing was changed.";
                case NO_FILE:
                    return "No legacy data file found.";
                default:
                    return "The legacy data file " + source.getFileName() + " was NOT imported. Nothing was changed "
                            + "in MySQL and the file was left as it was.\n\n" + String.join("\n", lastLines(log, 8))
                            + (logFile == null ? "" : "\n\nFull log: " + logFile.toAbsolutePath());
            }
        }

        private static List<String> lastLines(List<String> lines, int n) {
            return lines.subList(Math.max(0, lines.size() - n), lines.size());
        }
    }

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    /** Time-slot format used by the application ("09:00 AM"). */
    private static final DateTimeFormatter SLOT = new DateTimeFormatterBuilder()
            .parseCaseInsensitive().appendPattern("h:mm a").toFormatter(Locale.US);

    private final DatabaseConnection db;
    private final JdbcClinicRepository clinic;
    private final Path logDirectory;
    private final List<String> log = new ArrayList<>();

    public LegacyDataMigrator(DatabaseConnection db) {
        this(db, Paths.get("logs"));
    }

    public LegacyDataMigrator(DatabaseConnection db, Path logDirectory) {
        this.db = Objects.requireNonNull(db);
        this.clinic = new JdbcClinicRepository(db);
        this.logDirectory = logDirectory;
    }

    /** Imports the file when it (or its {@code .bak}) exists; otherwise returns {@link Status#NO_FILE}. */
    public Report migrateIfPresent(Path file) {
        Path backupOfFile = file.resolveSibling(file.getFileName() + ".bak");
        if (!Files.exists(file) && !Files.exists(backupOfFile)) {
            return new Report(Status.NO_FILE, file, null, null, 0, 0, 0, List.of());
        }
        return migrate(file);
    }

    /** Imports the file (see class comment). Never throws; failures are reported in the result. */
    public synchronized Report migrate(Path file) {
        log.clear();
        String stamp = LocalDateTime.now().format(STAMP);
        Path source = file.toAbsolutePath();
        info("Legacy migration started for " + source);
        try {
            Path hashed = Files.exists(source) ? source : source.resolveSibling(source.getFileName() + ".bak");
            String sha = sha256(hashed);
            info("SHA-256 of " + hashed.getFileName() + ": " + sha);
            if (alreadyMigrated(sha)) {
                info("This file was already imported (migration_history). Skipping, no changes made.");
                return finish(Status.ALREADY_MIGRATED, source, null, stamp, 0, 0, 0);
            }

            DataSnapshot snapshot;
            try {
                snapshot = new SerializedFileDataStore(source.toString()).load()
                        .orElseThrow(() -> new DataAccessException("file is empty"));
            } catch (DataAccessException ex) {
                error("The file could not be read: " + ex.getMessage()
                        + ". It may be damaged or from an incompatible version. The file was not changed.");
                return finish(Status.FAILED, source, null, stamp, 0, 0, 0);
            }

            Plan plan = plan(snapshot);
            info("Read " + plan.patients.size() + " patients, " + plan.appointments.size() + " appointments, "
                    + plan.visitCount + " visit records; next patient number " + snapshot.getPatientSequence()
                    + ", next booking number " + snapshot.getBookingSequence() + ".");
            if (!plan.problems.isEmpty()) {
                for (String p : plan.problems) {
                    error(p);
                }
                error("Validation failed: " + plan.problems.size() + " problem(s). Nothing was imported.");
                return finish(Status.FAILED, source, null, stamp, 0, 0, 0);
            }

            Path backup = source.resolveSibling(source.getFileName() + ".pre-mysql-" + stamp + ".bak");
            Files.copy(hashed, backup, StandardCopyOption.COPY_ATTRIBUTES);
            info("Backup copy written: " + backup);

            db.inTransaction(c -> {
                importRows(c, plan, snapshot, source, backup, sha);
                return null;
            }, "importing the legacy data file");
            info("Committed. Imported " + plan.patients.size() + " patients, " + plan.appointments.size()
                    + " appointments and " + plan.visitCount + " visit records.");
            return finish(Status.MIGRATED, source, backup, stamp, plan.patients.size(), plan.appointments.size(),
                    plan.visitCount);
        } catch (DatabaseException ex) {
            error("Rolled back, nothing was imported: " + ex.getMessage());
            return finish(Status.FAILED, source, null, stamp, 0, 0, 0);
        } catch (IOException | RuntimeException ex) {
            error("Migration stopped, nothing was imported: " + ex);
            return finish(Status.FAILED, source, null, stamp, 0, 0, 0);
        }
    }

    // ------------------------------------------------------------------ planning / validation

    private static final class Plan {
        final Map<String, Patient> patients = new LinkedHashMap<>();
        final List<Appointment> appointments = new ArrayList<>();
        final List<String> problems = new ArrayList<>();
        int visitCount;
    }

    private Plan plan(DataSnapshot s) {
        Plan plan = new Plan();
        for (Patient p : s.getPatients().values()) {
            if (p != null && p.getId() != null) {
                plan.patients.put(p.getId(), p);
            }
        }
        Set<String> appointmentIds = new HashSet<>();
        Map<String, String> activeSlots = new HashMap<>();
        for (Appointment a : s.getAppointments()) {
            if (a == null || a.getId() == null || a.getPatient() == null || a.getPatient().getId() == null) {
                warn("Skipped an appointment without ID or patient (V1.0 also ignored such entries).");
                continue;
            }
            if (!appointmentIds.add(a.getId())) {
                plan.problems.add("Duplicate booking ID " + a.getId() + ".");
                continue;
            }
            plan.patients.putIfAbsent(a.getPatient().getId(), a.getPatient());
            String status = AppointmentStatusPolicy.canonical(a.getStatus());
            if (status == null) {
                plan.problems.add(a.getId() + ": unknown status '" + a.getStatus() + "'.");
            } else if (!status.equals(a.getStatus())) {
                a.setStatus(status);
            }
            if (a.getDate() == null) {
                plan.problems.add(a.getId() + ": date is missing.");
            }
            if (a.getDoctor() == null || a.getDoctor().isBlank()) {
                plan.problems.add(a.getId() + ": doctor is missing.");
            }
            try {
                LocalTime.parse(a.getTime().trim(), SLOT);
            } catch (RuntimeException ex) {
                plan.problems.add(a.getId() + ": unrecognized time '" + a.getTime() + "'.");
            }
            if (AppointmentStatus.isActive(status) && a.getDate() != null) {
                String slot = a.getDoctor() + "|" + a.getDate() + "|" + a.getTime();
                String other = activeSlots.putIfAbsent(slot, a.getId());
                if (other != null) {
                    plan.problems.add(a.getId() + " and " + other + " are both active for " + slot.replace('|', ' ')
                            + " (MySQL allows one active booking per doctor, date and time).");
                }
            }
            plan.appointments.add(a);
        }
        for (Patient p : plan.patients.values()) {
            String category = PriorityPolicy.normalizeCategory(p.getPriorityCategory());
            if (category == null) {
                plan.problems.add(p.getId() + ": unknown priority category '" + p.getPriorityCategory() + "'.");
            } else if (!category.equals(p.getPriorityCategory())) {
                p.setPriority(category, p.getPriorityScore());
            }
            if (p.getName() == null || p.getPhone() == null || p.getSex() == null || p.getSymptoms() == null) {
                plan.problems.add(p.getId() + ": name, phone, sex or symptoms is missing.");
            }
            if (p.getAge() < 0 || p.getAge() > 120) {
                plan.problems.add(p.getId() + ": age " + p.getAge() + " is outside 0-120.");
            }
            if (p.getArrival() == null) {
                plan.problems.add(p.getId() + ": arrival time is missing.");
            }
            for (VisitNode n = p.getVisitHistoryHead(); n != null; n = n.getNext()) {
                plan.visitCount++;
                if (!parsableVisitDate(n.getDate())) {
                    plan.problems.add(p.getId() + ": unrecognized visit date '" + n.getDate() + "'.");
                }
            }
        }
        return plan;
    }

    private static boolean parsableVisitDate(String s) {
        if (s == null) {
            return false;
        }
        try {
            LocalDateTime.parse(s.trim());
            return true;
        } catch (RuntimeException ex) {
            try {
                LocalDate.parse(s.trim());
                return true;
            } catch (RuntimeException ex2) {
                return false;
            }
        }
    }

    // ------------------------------------------------------------------ writing

    private void importRows(Connection c, Plan plan, DataSnapshot s, Path source, Path backup, String sha)
            throws SQLException, DataAccessException {
        List<String> conflicts = new ArrayList<>();
        for (String id : plan.patients.keySet()) {
            if (clinic.patientExists(c, id)) {
                conflicts.add("patient " + id);
            }
        }
        for (Appointment a : plan.appointments) {
            if (clinic.appointmentExists(c, a.getId())) {
                conflicts.add("appointment " + a.getId());
            }
        }
        if (!conflicts.isEmpty()) {
            for (String conflict : conflicts) {
                error("Already in MySQL: " + conflict);
            }
            throw new DatabaseException(DatabaseException.Problem.CONSTRAINT_VIOLATION,
                    conflicts.size() + " record ID(s) from the file already exist in MySQL with possibly different data. "
                            + "To keep IDs unchanged the import needs an empty smartcare_db (see docs/DATABASE_MIGRATION_GUIDE.md).",
                    "", null);
        }

        ChangeSet cs = new ChangeSet();
        for (Patient p : plan.patients.values()) {
            cs.insertPatient(p);
        }
        for (Appointment a : plan.appointments) {
            cs.insertAppointment(a);
        }
        for (Patient p : plan.patients.values()) {
            List<VisitNode> oldestFirst = new ArrayList<>();
            for (VisitNode n = p.getVisitHistoryHead(); n != null; n = n.getNext()) {
                oldestFirst.add(n);
            }
            if (!oldestFirst.isEmpty()) {
                Collections.reverse(oldestFirst);
                cs.visitChange(new ChangeSet.VisitChange(p.getId(), 0, oldestFirst, null, null));
            }
        }
        int nextPatient = Math.max(s.getPatientSequence(), setting(c, "next_patient_number", AppConfig.FIRST_PATIENT_NUMBER));
        int nextBooking = Math.max(s.getBookingSequence(), setting(c, "next_booking_number", AppConfig.FIRST_BOOKING_NUMBER));
        cs.nextPatientNumber(nextPatient).nextBookingNumber(nextBooking);
        cs.audit(new AuditEntry(null, LocalDateTime.now(), null, "migration", "SYSTEM", "LEGACY_MIGRATION",
                "file", source.getFileName().toString(), plan.patients.size() + " patients, " + plan.appointments.size()
                + " appointments, " + plan.visitCount + " visits from " + source + " (sha256 " + sha + ")"));
        clinic.write(c, cs);
        info("Inserted rows; verifying inside the transaction...");

        verify(c, plan);

        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO migration_history (source_file, source_sha256, backup_file, patients_migrated, "
                        + "appointments_migrated, visits_migrated, log_text, migrated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, truncate(source.toString(), 500));
            ps.setString(2, sha);
            ps.setString(3, truncate(backup.toString(), 500));
            ps.setInt(4, plan.patients.size());
            ps.setInt(5, plan.appointments.size());
            ps.setInt(6, plan.visitCount);
            ps.setString(7, String.join("\n", log));
            ps.setObject(8, LocalDateTime.now().withNano(0));
            ps.executeUpdate();
        }
    }

    /** Reads the imported rows back and compares counts and key fields. */
    private void verify(Connection c, Plan plan) throws SQLException, DataAccessException {
        DataSnapshot stored = clinic.readAll(c);
        Map<String, Appointment> storedAppointments = new HashMap<>();
        for (Appointment a : stored.getAppointments()) {
            storedAppointments.put(a.getId(), a);
        }
        List<String> mismatches = new ArrayList<>();
        int visits = 0;
        for (Patient p : plan.patients.values()) {
            Patient sp = stored.getPatients().get(p.getId());
            if (sp == null) {
                mismatches.add("patient " + p.getId() + " missing after insert");
                continue;
            }
            int expected = 0;
            for (VisitNode n = p.getVisitHistoryHead(); n != null; n = n.getNext()) {
                expected++;
            }
            int actual = 0;
            for (VisitNode n = sp.getVisitHistoryHead(); n != null; n = n.getNext()) {
                actual++;
            }
            visits += actual;
            if (expected != actual) {
                mismatches.add("patient " + p.getId() + ": " + expected + " visits expected, " + actual + " stored");
            }
            if (sp.getPriorityScore() != p.getPriorityScore() || !sp.getPriorityCategory().equals(p.getPriorityCategory())) {
                mismatches.add("patient " + p.getId() + ": priority differs after insert");
            }
        }
        for (Appointment a : plan.appointments) {
            Appointment sa = storedAppointments.get(a.getId());
            if (sa == null) {
                mismatches.add("appointment " + a.getId() + " missing after insert");
            } else if (!sa.getStatus().equals(a.getStatus()) || !sa.getDate().equals(a.getDate())
                    || !sa.getPatient().getId().equals(a.getPatient().getId())) {
                mismatches.add("appointment " + a.getId() + " differs after insert");
            }
        }
        info("Verification: " + plan.patients.size() + " patients, " + plan.appointments.size() + " appointments, "
                + visits + " visits found in MySQL.");
        if (!mismatches.isEmpty()) {
            for (String m : mismatches) {
                error("Verification: " + m);
            }
            throw new DatabaseException(DatabaseException.Problem.SQL_ERROR,
                    "Verification failed (" + mismatches.size() + " mismatch(es)); the import was rolled back.", "", null);
        }
    }

    private boolean alreadyMigrated(String sha) throws DatabaseException {
        return db.query(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT migrated_at FROM migration_history WHERE source_sha256 = ?")) {
                ps.setString(1, sha);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        info("Previously imported on " + rs.getObject(1, LocalDateTime.class));
                        return true;
                    }
                    return false;
                }
            }
        }, "checking migration history");
    }

    private static int setting(Connection c, String key, int fallback) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT setting_value FROM system_settings WHERE setting_key = ?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    try {
                        return Integer.parseInt(rs.getString(1).trim());
                    } catch (NumberFormatException ex) {
                        return fallback;
                    }
                }
                return fallback;
            }
        }
    }

    // ------------------------------------------------------------------ logging

    private Report finish(Status status, Path source, Path backup, String stamp, int p, int a, int v) {
        Path logFile = null;
        if (logDirectory != null && status != Status.NO_FILE) {
            try {
                Files.createDirectories(logDirectory);
                logFile = logDirectory.resolve("migration-" + stamp + ".log");
                Files.write(logFile, log, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                System.err.println("Could not write migration log: " + ex.getMessage());
                logFile = null;
            }
        }
        return new Report(status, source, backup, logFile, p, a, v, log);
    }

    private void info(String message) {
        add("INFO ", message);
    }

    private void warn(String message) {
        add("WARN ", message);
    }

    private void error(String message) {
        add("ERROR", message);
    }

    private void add(String level, String message) {
        String line = LocalDateTime.now().withNano(0) + " " + level + " " + message;
        log.add(line);
        System.out.println("[migration] " + line);
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(s.length() - max);
    }

    static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IOException("SHA-256 not available", ex);
        }
    }

    /**
     * Command-line migration: {@code LegacyDataMigrator [path/to/smartcare-data.bin]}.
     * Uses the same database settings as the application.
     */
    public static void main(String[] args) {
        Path file = Paths.get(args.length > 0 ? args[0] : AppConfig.DATA_FILE);
        DatabaseConfig config = DatabaseConfig.load();
        System.out.println("Database: " + config);
        try (DatabaseConnection db = new DatabaseConnection(config)) {
            new DatabaseInitializer(db).initialize();
            Report report = new LegacyDataMigrator(db).migrateIfPresent(file);
            System.out.println(report.summary());
            System.exit(report.getStatus() == Status.FAILED ? 1 : 0);
        } catch (DatabaseException ex) {
            System.err.println(ex.describe());
            System.exit(2);
        }
    }
}
