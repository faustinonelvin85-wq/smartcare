package com.smartcare.database;

import com.smartcare.config.DatabaseConfig;
import com.smartcare.exception.DataAccessException;
import com.smartcare.exception.DatabaseException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Opens and manages the application's MySQL connection.
 *
 * <p>A desktop application with one user at a time does not need a connection pool: a single
 * connection is opened lazily, validated before reuse ({@link Connection#isValid}) and reopened
 * automatically after it was lost. All access is serialized through this object.</p>
 *
 * <p>{@link #inTransaction} runs a unit of work with auto-commit off, commits on success and
 * rolls back on any failure, so a multi-statement change is stored completely or not at all.</p>
 */
public class DatabaseConnection implements AutoCloseable {

    /** Connector/J driver class (from com.mysql:mysql-connector-j). */
    public static final String MYSQL_DRIVER = "com.mysql.cj.jdbc.Driver";

    /** A unit of database work that receives an open connection. */
    @FunctionalInterface
    public interface Work<T> {
        T run(Connection connection) throws SQLException, DataAccessException;
    }

    private final DatabaseConfig config;
    private final String driverClass;
    private Connection connection;
    private boolean driverChecked;

    public DatabaseConnection(DatabaseConfig config) {
        this(config, MYSQL_DRIVER);
    }

    /** Allows tests to simulate a missing driver. */
    DatabaseConnection(DatabaseConfig config, String driverClass) {
        this.config = Objects.requireNonNull(config);
        this.driverClass = Objects.requireNonNull(driverClass);
    }

    public DatabaseConfig getConfig() {
        return config;
    }

    /**
     * Opens a connection (or checks the current one) and runs {@code SELECT 1}.
     *
     * @throws DatabaseException with a classified problem when MySQL cannot be used
     */
    public synchronized void verify() throws DatabaseException {
        query(c -> {
            try (var st = c.createStatement(); var rs = st.executeQuery("SELECT 1")) {
                rs.next();
            }
            return null;
        }, "checking the MySQL connection");
    }

    /** Runs read-only work (auto-commit). */
    public synchronized <T> T query(Work<T> work, String context) throws DatabaseException {
        Connection c = connection();
        try {
            return work.run(c);
        } catch (SQLException ex) {
            dropIfBroken(ex);
            throw DatabaseDiagnostics.translate(ex, config, context);
        } catch (DatabaseException ex) {
            throw ex;
        } catch (DataAccessException | RuntimeException ex) {
            throw DatabaseDiagnostics.translate(ex, config, context);
        }
    }

    /**
     * Runs {@code work} in one transaction: commit when it returns, rollback when it throws.
     *
     * @throws DatabaseException when the work or the commit fails (the transaction is rolled back)
     */
    public synchronized <T> T inTransaction(Work<T> work, String context) throws DatabaseException {
        Connection c = connection();
        boolean previousAutoCommit = true;
        try {
            previousAutoCommit = c.getAutoCommit();
            c.setAutoCommit(false);
            T result = work.run(c);
            c.commit();
            return result;
        } catch (SQLException | DataAccessException | RuntimeException ex) {
            rollbackQuietly(c, ex);
            if (ex instanceof SQLException) {
                dropIfBroken((SQLException) ex);
            }
            throw DatabaseDiagnostics.translate(ex, config, context);
        } finally {
            restoreAutoCommit(c, previousAutoCommit);
        }
    }

    /** Returns the shared open connection, opening or reopening it when necessary. */
    synchronized Connection connection() throws DatabaseException {
        try {
            if (connection != null && connection.isValid(2)) {
                return connection;
            }
        } catch (SQLException ex) {
            // fall through and reconnect
        }
        closeQuietly();
        connection = open(config.jdbcUrl(), "connecting to MySQL");
        return connection;
    }

    /** Opens a connection to the server without selecting a database (used to create it). */
    Connection openServerConnection() throws DatabaseException {
        return open(config.serverUrl(), "connecting to the MySQL server");
    }

    private Connection open(String url, String context) throws DatabaseException {
        ensureDriver();
        if (!config.hasUser()) {
            throw DatabaseDiagnostics.missingCredentials(config);
        }
        try {
            return DriverManager.getConnection(url, config.getUser(), config.getPassword());
        } catch (SQLException ex) {
            throw DatabaseDiagnostics.translate(ex, config, context);
        }
    }

    private void ensureDriver() throws DatabaseException {
        if (driverChecked) {
            return;
        }
        try {
            Class.forName(driverClass);
            driverChecked = true;
        } catch (ClassNotFoundException | LinkageError ex) {
            throw DatabaseDiagnostics.missingDriver(driverClass, ex);
        }
    }

    private void dropIfBroken(SQLException ex) {
        String state = ex.getSQLState();
        if (state != null && state.startsWith("08")) {
            closeQuietly();
        }
    }

    private static void rollbackQuietly(Connection c, Exception cause) {
        try {
            c.rollback();
        } catch (SQLException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    private void restoreAutoCommit(Connection c, boolean value) {
        try {
            if (!c.isClosed()) {
                c.setAutoCommit(value);
            }
        } catch (SQLException ex) {
            closeQuietly();
        }
    }

    private void closeQuietly() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
                // nothing useful to do
            }
            connection = null;
        }
    }

    @Override
    public synchronized void close() {
        closeQuietly();
    }
}
