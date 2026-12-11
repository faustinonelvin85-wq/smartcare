package com.smartcare.database;

import com.smartcare.config.ClinicCatalog;
import com.smartcare.config.DatabaseConfig;
import com.smartcare.exception.DatabaseException;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Prepares the database on start-up:
 * <ol>
 *   <li>connects (and, if allowed, creates the database when MySQL reports it missing);</li>
 *   <li>creates any missing table from {@code database/smartcare_db.sql};</li>
 *   <li>inserts the seed rows that are missing (settings, doctors, initial accounts) with
 *       {@code INSERT IGNORE}, so existing data is never changed;</li>
 *   <li>makes sure every doctor in {@link ClinicCatalog} exists;</li>
 *   <li>checks the schema version.</li>
 * </ol>
 */
public class DatabaseInitializer {

    /** Schema version this build expects in {@code system_settings.schema_version}. */
    public static final int SCHEMA_VERSION = 1;

    /** Tables the application needs. */
    public static final List<String> REQUIRED_TABLES = List.of(
            "system_settings", "doctors", "patients", "users", "appointments",
            "visit_history", "notifications", "audit_logs", "migration_history");

    private final DatabaseConnection db;

    public DatabaseInitializer(DatabaseConnection db) {
        this.db = Objects.requireNonNull(db);
    }

    /** What {@link #initialize()} did, for logging. */
    public static final class Result {
        private final boolean databaseCreated;
        private final List<String> tablesCreated;

        Result(boolean databaseCreated, List<String> tablesCreated) {
            this.databaseCreated = databaseCreated;
            this.tablesCreated = List.copyOf(tablesCreated);
        }

        public boolean isDatabaseCreated() { return databaseCreated; }
        public List<String> getTablesCreated() { return tablesCreated; }

        @Override
        public String toString() {
            return (databaseCreated ? "database created; " : "")
                    + (tablesCreated.isEmpty() ? "schema up to date" : "tables created: " + tablesCreated);
        }
    }

    /**
     * Runs the start-up preparation.
     *
     * @throws DatabaseException with an explanation when MySQL cannot be used
     */
    public Result initialize() throws DatabaseException {
        boolean created = false;
        try {
            db.verify();
        } catch (DatabaseException ex) {
            if (ex.getProblem() != DatabaseException.Problem.UNKNOWN_DATABASE || !db.getConfig().isAutoCreateDatabase()) {
                throw ex;
            }
            createDatabase();
            created = true;
            db.verify();
        }

        SqlScript script;
        try {
            script = SqlScript.loadSchema();
        } catch (IOException ex) {
            throw new DatabaseException(DatabaseException.Problem.SCHEMA_MISSING,
                    "The schema script could not be read: " + ex.getMessage(),
                    "Make sure database/smartcare_db.sql exists and rebuild the project.", ex);
        }

        List<String> missingBefore = missingTables();
        List<String> statements = script.applicationStatements();
        db.query(c -> {
            try (Statement st = c.createStatement()) {
                for (String sql : statements) {
                    // Schema statements are only needed when something is missing. Skipping them
                    // otherwise lets a least-privilege account (no CREATE) start the application.
                    if (SqlScript.isDdl(sql) && missingBefore.isEmpty()) {
                        continue;
                    }
                    st.execute(sql);
                }
            }
            ensureCatalogDoctors(c);
            return null;
        }, "creating SmartCare tables");

        List<String> stillMissing = missingTables();
        if (!stillMissing.isEmpty()) {
            throw new DatabaseException(DatabaseException.Problem.SCHEMA_MISSING,
                    "These tables are still missing in " + db.getConfig().getDatabase() + ": " + stillMissing,
                    "Run database/smartcare_db.sql in MySQL Workbench as an administrator account.", null);
        }
        checkSchemaVersion();
        List<String> createdTables = new ArrayList<>(missingBefore);
        return new Result(created, createdTables);
    }

    /** Tables from {@link #REQUIRED_TABLES} that do not exist yet. */
    public List<String> missingTables() throws DatabaseException {
        return db.query(c -> {
            Set<String> existing = new HashSet<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    existing.add(rs.getString(1).toLowerCase(Locale.ROOT));
                }
            }
            List<String> missing = new ArrayList<>();
            for (String t : REQUIRED_TABLES) {
                if (!existing.contains(t)) {
                    missing.add(t);
                }
            }
            return missing;
        }, "checking SmartCare tables");
    }

    private void createDatabase() throws DatabaseException {
        DatabaseConfig cfg = db.getConfig();
        // The name is validated by DatabaseConfig (letters, digits, underscore), so quoting it is safe.
        String sql = "CREATE DATABASE IF NOT EXISTS `" + cfg.getDatabase()
                + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci";
        try (Connection c = db.openServerConnection(); Statement st = c.createStatement()) {
            st.executeUpdate(sql);
            System.out.println("SmartCare: created database " + cfg.getDatabase());
        } catch (SQLException ex) {
            throw DatabaseDiagnostics.translate(ex, cfg, "creating database " + cfg.getDatabase());
        }
    }

    private static void ensureCatalogDoctors(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT IGNORE INTO doctors (full_name) VALUES (?)")) {
            for (String doctor : ClinicCatalog.DOCTORS) {
                ps.setString(1, doctor);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void checkSchemaVersion() throws DatabaseException {
        Integer version = db.query(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT setting_value FROM system_settings WHERE setting_key = 'schema_version'");
                 ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Integer.valueOf(rs.getString(1).trim()) : null;
            }
        }, "reading the schema version");
        if (version == null || version > SCHEMA_VERSION) {
            throw new DatabaseException(DatabaseException.Problem.SCHEMA_MISSING,
                    "Unsupported SmartCare schema version " + version + " (this build expects " + SCHEMA_VERSION + ").",
                    "Use the smartcare_db.sql script that came with this version of the application.", null);
        }
    }
}
