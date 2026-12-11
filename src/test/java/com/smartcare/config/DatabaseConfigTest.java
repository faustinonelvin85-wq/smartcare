package com.smartcare.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseConfigTest {

    @TempDir
    Path dir;

    @Test
    void defaultsAreLocalhost3306SmartcareDbWithoutCredentials() {
        Properties sys = new Properties();
        sys.setProperty("user.home", dir.toString());
        sys.setProperty("smartcare.config", dir.resolve("missing.properties").toString());
        DatabaseConfig c = DatabaseConfig.load(sys, Map.of());
        assertEquals("localhost", c.getHost());
        assertEquals(3306, c.getPort());
        assertEquals("smartcare_db", c.getDatabase());
        assertFalse(c.hasUser());
        assertTrue(c.jdbcUrl().startsWith("jdbc:mysql://localhost:3306/smartcare_db?"));
        assertTrue(c.serverUrl().startsWith("jdbc:mysql://localhost:3306/?"));
    }

    @Test
    void fileThenEnvironmentThenSystemPropertiesOverride() throws Exception {
        Path file = dir.resolve("db.properties");
        Files.writeString(file, "db.user=fromFile\ndb.password=secret\ndb.port=3307\ndb.name=clinic\n");
        Properties sys = new Properties();
        sys.setProperty("smartcare.config", file.toString());
        sys.setProperty("smartcare.db.port", "3308");
        DatabaseConfig c = DatabaseConfig.load(sys, Map.of("SMARTCARE_DB_USER", "fromEnv"));
        assertEquals("fromEnv", c.getUser());
        assertEquals("secret", c.getPassword());
        assertEquals(3308, c.getPort());
        assertEquals("clinic", c.getDatabase());
        assertFalse(c.toString().contains("secret"), "the password is never printed");
    }

    @Test
    void unsafeDatabaseNamesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new DatabaseConfig("localhost", 3306, "x;DROP DATABASE y", "u", "p", "", true, null));
    }
}
