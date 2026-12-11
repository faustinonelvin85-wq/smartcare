package com.smartcare.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcare.config.DatabaseConfig;
import com.smartcare.exception.DatabaseException;
import com.smartcare.exception.DatabaseException.Problem;
import java.net.ServerSocket;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

/** Error classification that works without a running MySQL server. */
class DatabaseDiagnosticsTest {

    private static DatabaseConfig config(int port, String user) {
        return new DatabaseConfig("localhost", port, "smartcare_db", user, "pw", "connectTimeout=2000", false, "test");
    }

    @Test
    void missingUsernameIsReported() {
        DatabaseException ex = assertThrows(DatabaseException.class, () -> {
            try (var db = new DatabaseConnection(config(3306, ""))) {
                db.verify();
            }
        });
        assertEquals(Problem.MISSING_CREDENTIALS, ex.getProblem());
    }

    @Test
    void missingDriverIsReported() {
        DatabaseException ex = assertThrows(DatabaseException.class, () -> {
            try (var db = new DatabaseConnection(config(3306, "u"), "com.example.NoSuchDriver")) {
                db.verify();
            }
        });
        assertEquals(Problem.MISSING_DRIVER, ex.getProblem());
        assertTrue(ex.getHint().contains("mysql-connector-j"));
    }

    @Test
    void closedLocalPortMeansServerNotRunning() throws Exception {
        int freePort;
        try (ServerSocket s = new ServerSocket(0)) {
            freePort = s.getLocalPort();
        }
        DatabaseException ex = assertThrows(DatabaseException.class, () -> {
            try (var db = new DatabaseConnection(config(freePort, "u"))) {
                db.verify();
            }
        });
        assertEquals(Problem.SERVER_NOT_RUNNING, ex.getProblem(), ex.describe());
        assertTrue(ex.getHint().contains("MySQL Workbench is only a client"));
    }

    @Test
    void vendorCodesAreClassified() {
        DatabaseConfig c = config(3306, "app");
        assertEquals(Problem.ACCESS_DENIED, DatabaseDiagnostics.translate(
                new SQLException("Access denied for user 'app'@'localhost' (using password: YES)", "28000", 1045), c, "x").getProblem());
        assertEquals(Problem.UNKNOWN_DATABASE, DatabaseDiagnostics.translate(
                new SQLException("Unknown database 'smartcare_db'", "42000", 1049), c, "x").getProblem());
        assertEquals(Problem.PERMISSION_DENIED, DatabaseDiagnostics.translate(
                new SQLException("Access denied for user 'app'@'localhost' to database 'smartcare_db'", "42000", 1044), c, "x").getProblem());
        assertEquals(Problem.CONSTRAINT_VIOLATION, DatabaseDiagnostics.translate(
                new SQLException("Duplicate entry", "23000", 1062), c, "x").getProblem());
        assertEquals(Problem.SCHEMA_MISSING, DatabaseDiagnostics.translate(
                new SQLException("Table 'smartcare_db.users' doesn't exist", "42S02", 1146), c, "x").getProblem());
        assertEquals(Problem.SQL_ERROR, DatabaseDiagnostics.translate(
                new SQLException("You have an error in your SQL syntax", "42000", 1064), c, "x").getProblem());
        // Connector/J 8.4 wraps "Access denied" inside a generic connection exception
        SQLException wrapped = new SQLException("Cannot connect to MySQL server on localhost:3,306.", "08S01", 0,
                new RuntimeException("Access denied for user 'app'@'localhost' (using password: YES)"));
        assertEquals(Problem.ACCESS_DENIED, DatabaseDiagnostics.translate(wrapped, c, "x").getProblem());
    }
}
