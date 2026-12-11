package com.smartcare.database;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import com.smartcare.exception.DatabaseException;

/**
 * Loads the bundled fictional demo data (500 patients, 150 clinicians,
 * ~600 appointments) the FIRST time the app starts on an empty database,
 * so the dashboard is not empty during a demo / school project presentation.
 *
 * <p>Rules (safe by design):
 * <ul>
 *   <li>Runs ONLY when demo mode is ON: system property {@code -Dsmartcare.demoData=true}
 *       or environment variable {@code SMARTCARE_DEMO_DATA=true}.</li>
 *   <li>Runs ONLY when the {@code patients} table is empty — it can never
 *       duplicate or overwrite real records. Every INSERT is also
 *       {@code INSERT IGNORE}.</li>
 *   <li>The seeded rows are clearly fictional (demo names, example.com e-mails).
 *       Turn demo mode OFF for any real clinic use.</li>
 * </ul>
 */
public final class DemoDataSeeder {

    /** Classpath location of the packaged seed script (db/seed_demo_500.sql in the jar). */
    public static final String RESOURCE = "/db/seed_demo_500.sql";
    /** Project-relative fallback when running from source. */
    public static final String PROJECT_FILE = "database/seed_demo_500.sql";
    /** Marker setting so re-runs can see the demo was loaded. */
    public static final String SETTING_KEY = "demo_seed_loaded";

    private final DatabaseConnection db;

    public DemoDataSeeder(DatabaseConnection db) {
        this.db = db;
    }

    /** True when demo mode was requested via -Dsmartcare.demoData=true or SMARTCARE_DEMO_DATA=true. */
    public static boolean isDemoModeEnabled() {
        String prop = System.getProperty("smartcare.demoData");
        if (prop != null) {
            return Boolean.parseBoolean(prop.trim());
        }
        String env = System.getenv("SMARTCARE_DEMO_DATA");
        return env != null && Boolean.parseBoolean(env.trim());
    }

    /**
     * If demo mode is on and {@code patients} is empty, load the seed script now.
     *
     * @return a short human-readable summary (also printed), or {@code null} when nothing was loaded
     */
    public String seedIfEmpty() throws DatabaseException {
        if (!isDemoModeEnabled()) {
            return null;
        }
        long patientCount = db.query(c -> {
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM patients")) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }, "checking patients for demo seed");
        if (patientCount > 0) {
            System.out.println("SmartCare: demo seed skipped (patients table already has "
                    + patientCount + " rows).");
            return null;
        }

        SqlScript script = loadSeedScript();

        // Run every statement except USE/CREATE DATABASE (we are already connected
        // to the configured database), exactly like DatabaseInitializer does.
        List<String> statements = script.applicationStatements();
        db.query(c -> {
            try (Statement st = c.createStatement()) {
                for (String sql : statements) {
                    // Skip DDL here: tables were already created by DatabaseInitializer.
                    if (SqlScript.isDdl(sql)) {
                        continue;
                    }
                    st.execute(sql);
                }
            }
            return null;
        }, "loading demo data");

        long after = db.query(c -> {
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM patients")) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }, "counting seeded patients");

        markSeeded();
        String summary = "Demo data loaded: " + after + " patients (plus doctors/nurses "
                + "and appointments). Fictional data for demo only.";
        System.out.println("SmartCare: " + summary);
        return summary;
    }

    private void markSeeded() {
        try {
            db.query(c -> {
                try (var ps = c.prepareStatement(
                        "INSERT INTO system_settings (setting_key, setting_value, description) VALUES (?, '1', ?) "
                                + "ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value), updated_at = CURRENT_TIMESTAMP")) {
                    ps.setString(1, SETTING_KEY);
                    ps.setString(2, "Demo data (seed_demo_500.sql) loaded automatically on first run");
                    ps.executeUpdate();
                }
                return null;
            }, "marking demo seed");
        } catch (DatabaseException ex) {
            // Non-fatal: the patients-empty check already prevents duplicates.
            System.err.println("SmartCare: could not write demo marker: " + ex.getMessage());
        }
    }

    private SqlScript loadSeedScript() throws DatabaseException {
        try (InputStream in = DemoDataSeeder.class.getResourceAsStream(RESOURCE)) {
            if (in != null) {
                return SqlScript.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (IOException ex) {
            throw new DatabaseException(DatabaseException.Problem.SCHEMA_MISSING,
                    "Demo seed script could not be read: " + ex.getMessage(),
                    "Keep database/seed_demo_500.sql next to the project and rebuild.", ex);
        }
        Path file = Paths.get(PROJECT_FILE);
        if (Files.isRegularFile(file)) {
            try {
                return SqlScript.parse(Files.readString(file, StandardCharsets.UTF_8));
            } catch (IOException ex) {
                throw new DatabaseException(DatabaseException.Problem.SCHEMA_MISSING,
                        "Demo seed script could not be read: " + ex.getMessage(),
                        "Check " + PROJECT_FILE + " in the project folder.", ex);
            }
        }
        throw new DatabaseException(DatabaseException.Problem.SCHEMA_MISSING,
                "Demo seed script not found on the classpath (" + RESOURCE + ") or at "
                        + file.toAbsolutePath(),
                "Rebuild the jar, or keep " + PROJECT_FILE + " next to pom.xml.", null);
    }
}
