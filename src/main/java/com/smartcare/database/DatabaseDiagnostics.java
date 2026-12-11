package com.smartcare.database;

import com.smartcare.config.DatabaseConfig;
import com.smartcare.exception.DatabaseException;
import com.smartcare.exception.DatabaseException.Problem;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.sql.SQLException;
import java.util.Locale;

/**
 * Turns low-level JDBC / network exceptions into a {@link DatabaseException} that says, in plain
 * words, what went wrong and how to fix it.
 *
 * <p>The whole cause chain is inspected because Connector/J often wraps the real reason (for
 * example "Access denied") inside a generic "Cannot connect to MySQL server" exception.</p>
 */
public final class DatabaseDiagnostics {

    // MySQL server error numbers (https://dev.mysql.com/doc/mysql-errors/8.0/en/server-error-reference.html)
    static final int ER_ACCESS_DENIED = 1045;
    static final int ER_DBACCESS_DENIED = 1044;
    static final int ER_BAD_DB = 1049;
    static final int ER_NO_SUCH_TABLE = 1146;
    static final int ER_TABLEACCESS_DENIED = 1142;
    static final int ER_SPECIFIC_ACCESS_DENIED = 1227;
    static final int ER_DUP_ENTRY = 1062;
    static final int ER_ROW_IS_REFERENCED = 1451;
    static final int ER_NO_REFERENCED_ROW = 1452;
    static final int ER_CHECK_CONSTRAINT = 3819;
    static final int ER_DATA_TOO_LONG = 1406;

    private DatabaseDiagnostics() {
    }

    /** Problem raised when the JDBC driver class cannot be loaded. */
    public static DatabaseException missingDriver(String driverClass, Throwable cause) {
        return new DatabaseException(Problem.MISSING_DRIVER,
                "The MySQL JDBC driver (" + driverClass + ") was not found.",
                "The driver comes from the Maven dependency com.mysql:mysql-connector-j declared in pom.xml.\n"
                        + "In NetBeans: right-click the project > Build with Dependencies (internet needed once).\n"
                        + "When running the jar, keep the target/lib folder next to the jar.",
                cause);
    }

    /** Problem raised when no username is configured. */
    public static DatabaseException missingCredentials(DatabaseConfig config) {
        return new DatabaseException(Problem.MISSING_CREDENTIALS,
                "No MySQL username is configured (settings: " + config.getSource() + ").",
                "Copy smartcare-db.properties.example to smartcare-db.properties in the project folder\n"
                        + "and fill in db.user and db.password (see docs/MYSQL_SETUP_GUIDE.md).",
                null);
    }

    /**
     * Classifies any exception thrown while connecting or executing SQL.
     *
     * @param context short description of what was being done, e.g. "connecting to MySQL"
     */
    public static DatabaseException translate(Throwable error, DatabaseConfig config, String context) {
        if (error instanceof DatabaseException) {
            return (DatabaseException) error;
        }
        String where = config.getHost() + ":" + config.getPort();
        SQLException sql = firstSql(error);
        int code = vendorCode(error);
        String text = allMessages(error);
        String lower = text.toLowerCase(Locale.ROOT);

        if (code == ER_DBACCESS_DENIED || (code == 0 && lower.contains("access denied for user")
                && lower.contains("to database"))) {
            return new DatabaseException(Problem.PERMISSION_DENIED,
                    "The MySQL account '" + config.getUser() + "' may not use the database '" + config.getDatabase()
                            + "' (or the database does not exist).",
                    "Run database/smartcare_db.sql in MySQL Workbench as root to create the database, then grant the account\n"
                            + "access to it (see docs/MYSQL_SETUP_GUIDE.md, step 5). Also check db.name in " + config.getSource() + ".",
                    error);
        }
        if (code == ER_ACCESS_DENIED || (code == 0 && lower.contains("access denied for user"))) {
            return new DatabaseException(Problem.ACCESS_DENIED,
                    "MySQL rejected the username or password for '" + config.getUser() + "' on " + where + ".",
                    "Check db.user and db.password in " + config.getSource() + ".\n"
                            + "In MySQL Workbench you can test the same account: Database > Connect to Database.",
                    error);
        }
        if (code == ER_BAD_DB || lower.contains("unknown database")) {
            return new DatabaseException(Problem.UNKNOWN_DATABASE,
                    "The database '" + config.getDatabase() + "' does not exist on " + where + ".",
                    "Open MySQL Workbench and run database/smartcare_db.sql (File > Open SQL Script, then Execute),\n"
                            + "or allow the app to create it (db.autoCreateDatabase=true and the account needs CREATE privilege).",
                    error);
        }
        if (code == ER_TABLEACCESS_DENIED || code == ER_SPECIFIC_ACCESS_DENIED) {
            return new DatabaseException(Problem.PERMISSION_DENIED,
                    "The MySQL account '" + config.getUser() + "' is not allowed to do this while " + context + ": "
                            + firstLine(sql == null ? text : sql.getMessage()),
                    "Grant the account access to " + config.getDatabase() + " (see docs/MYSQL_SETUP_GUIDE.md, step 5).",
                    error);
        }
        if (lower.contains("public key retrieval is not allowed")) {
            return new DatabaseException(Problem.PUBLIC_KEY_RETRIEVAL,
                    "MySQL needs SSL or public key retrieval to check this account's password.",
                    "Add allowPublicKeyRetrieval=true to db.params in " + config.getSource() + "\n"
                            + "(for example: db.params=" + DatabaseConfig.DEFAULT_PARAMS + "&allowPublicKeyRetrieval=true).",
                    error);
        }
        if (code == ER_NO_SUCH_TABLE) {
            return new DatabaseException(Problem.SCHEMA_MISSING,
                    "A SmartCare table is missing in '" + config.getDatabase() + "': " + firstLine(sql.getMessage()),
                    "Run database/smartcare_db.sql in MySQL Workbench, then start the application again.",
                    error);
        }
        if (code == ER_DUP_ENTRY || code == ER_ROW_IS_REFERENCED || code == ER_NO_REFERENCED_ROW
                || code == ER_CHECK_CONSTRAINT || code == ER_DATA_TOO_LONG
                || (sql != null && sql.getSQLState() != null && sql.getSQLState().startsWith("23"))) {
            return new DatabaseException(Problem.CONSTRAINT_VIOLATION,
                    "The database rejected the change while " + context + ": " + firstLine(sql == null ? text : sql.getMessage()),
                    "", error);
        }
        if (has(error, UnknownHostException.class)) {
            return new DatabaseException(Problem.UNKNOWN_HOST,
                    "The database host '" + config.getHost() + "' could not be found.",
                    "Check db.host in " + config.getSource() + " (use localhost for MySQL on this computer).",
                    error);
        }
        if (has(error, ConnectException.class) || lower.contains("connection refused")) {
            if (config.isLocalHost()) {
                return new DatabaseException(Problem.SERVER_NOT_RUNNING,
                        "MySQL Server is not running on " + where + " (connection refused).",
                        "MySQL Workbench is only a client; the MySQL Server service must be running.\n"
                                + "Windows: press Win+R, type services.msc, find MySQL80, click Start\n"
                                + "(or in Workbench: Server > Startup/Shutdown > Start Server).\n"
                                + "If MySQL uses another port, set db.port in " + config.getSource() + ".",
                        error);
            }
            return new DatabaseException(Problem.CONNECTION_REFUSED,
                    "The connection to " + where + " was refused.",
                    "Check that MySQL Server runs on that computer, listens on port " + config.getPort()
                            + " and that the firewall allows it.",
                    error);
        }
        if (has(error, SocketTimeoutException.class) || has(error, NoRouteToHostException.class)
                || lower.contains("connect timed out")) {
            return new DatabaseException(Problem.TIMEOUT,
                    "MySQL on " + where + " did not answer in time.",
                    "Check the host name, the network and the firewall.", error);
        }
        if (sql != null && sql.getSQLState() != null && sql.getSQLState().startsWith("08")) {
            return new DatabaseException(Problem.CONNECTION_LOST,
                    "Lost or could not open the connection to MySQL on " + where + " while " + context + ": "
                            + firstLine(rootMessage(error)),
                    "Check that MySQL Server is running, then try again.", error);
        }
        return new DatabaseException(Problem.SQL_ERROR,
                "A database error occurred while " + context + ": " + firstLine(sql == null ? rootMessage(error) : sql.getMessage()),
                "", error);
    }

    // ------------------------------------------------------------------ helpers

    private static SQLException firstSql(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLException) {
                return (SQLException) c;
            }
        }
        return null;
    }

    /** First non-zero MySQL error number found in the chain (SQLException or driver exception). */
    static int vendorCode(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLException && ((SQLException) c).getErrorCode() != 0) {
                return ((SQLException) c).getErrorCode();
            }
            // Connector/J's CJException exposes getVendorCode(); read it without a compile-time dependency.
            try {
                Object v = c.getClass().getMethod("getVendorCode").invoke(c);
                if (v instanceof Integer && (Integer) v != 0) {
                    return (Integer) v;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // not a driver exception
            }
        }
        return 0;
    }

    private static boolean has(Throwable t, Class<? extends Throwable> type) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (type.isInstance(c)) {
                return true;
            }
        }
        return false;
    }

    private static String allMessages(Throwable t) {
        StringBuilder sb = new StringBuilder();
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c.getMessage() != null) {
                sb.append(c.getMessage()).append('\n');
            }
        }
        return sb.toString();
    }

    private static String rootMessage(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }

    private static String firstLine(String s) {
        if (s == null) {
            return "";
        }
        int nl = s.indexOf('\n');
        return (nl < 0 ? s : s.substring(0, nl)).trim();
    }
}
