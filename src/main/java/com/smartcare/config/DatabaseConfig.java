package com.smartcare.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * MySQL connection settings. Credentials are never stored in source code.
 *
 * <p>Values are read in this order (later sources override earlier ones):</p>
 * <ol>
 *   <li>built-in defaults: {@code localhost}, {@code 3306}, {@code smartcare_db} (no user, no password);</li>
 *   <li>a properties file: the path in system property {@code smartcare.config} or environment
 *       variable {@code SMARTCARE_CONFIG}; otherwise {@code smartcare-db.properties} in the working
 *       directory; otherwise {@code <user home>/.smartcare/smartcare-db.properties};</li>
 *   <li>environment variables {@code SMARTCARE_DB_HOST}, {@code _PORT}, {@code _NAME}, {@code _USER},
 *       {@code _PASSWORD}, {@code _PARAMS};</li>
 *   <li>system properties {@code smartcare.db.host}, {@code .port}, {@code .name}, {@code .user},
 *       {@code .password}, {@code .params} (for example {@code -Dsmartcare.db.user=...}).</li>
 * </ol>
 * See {@code smartcare-db.properties.example} in the project folder.
 */
public final class DatabaseConfig {

    /** Default properties file name (searched in the working directory). */
    public static final String FILE_NAME = "smartcare-db.properties";

    /** Default database name. */
    public static final String DEFAULT_DATABASE = "smartcare_db";

    /** Default extra JDBC URL parameters. */
    public static final String DEFAULT_PARAMS = "connectTimeout=5000&socketTimeout=60000"
            + "&characterEncoding=UTF-8&sslMode=PREFERRED";

    private static final Pattern DATABASE_NAME = Pattern.compile("[A-Za-z0-9_]{1,64}");
    private static final Pattern HOST_NAME = Pattern.compile("[A-Za-z0-9.\\-:\\[\\]]{1,255}");

    private final String host;
    private final int port;
    private final String database;
    private final String user;
    private final String password;
    private final String params;
    private final boolean autoCreateDatabase;
    private final String source;

    public DatabaseConfig(String host, int port, String database, String user, String password,
                          String params, boolean autoCreateDatabase, String source) {
        this.host = blankToDefault(host, "localhost");
        this.port = port <= 0 ? 3306 : port;
        this.database = blankToDefault(database, DEFAULT_DATABASE);
        this.user = user == null ? "" : user.trim();
        this.password = password == null ? "" : password;
        this.params = params == null ? DEFAULT_PARAMS : params.trim();
        this.autoCreateDatabase = autoCreateDatabase;
        this.source = source == null ? "defaults" : source;
        if (!DATABASE_NAME.matcher(this.database).matches()) {
            throw new IllegalArgumentException("Invalid database name (letters, digits and _ only): " + this.database);
        }
        if (!HOST_NAME.matcher(this.host).matches()) {
            throw new IllegalArgumentException("Invalid database host: " + this.host);
        }
    }

    /** Loads the configuration from the standard locations (see class comment). */
    public static DatabaseConfig load() {
        return load(System.getProperties(), System.getenv());
    }

    /** Loads the configuration from the given system properties and environment (testable). */
    public static DatabaseConfig load(Properties system, Map<String, String> env) {
        Properties file = new Properties();
        String source = "defaults";
        Optional<Path> configFile = locateFile(system, env);
        if (configFile.isPresent()) {
            try (InputStream in = Files.newInputStream(configFile.get())) {
                file.load(in);
                source = configFile.get().toAbsolutePath().toString();
            } catch (IOException ex) {
                System.err.println("Could not read " + configFile.get() + ": " + ex.getMessage());
            }
        }
        String host = pick(system, env, file, "host");
        String port = pick(system, env, file, "port");
        String name = pick(system, env, file, "name");
        String user = pick(system, env, file, "user");
        String password = pick(system, env, file, "password");
        String params = pick(system, env, file, "params");
        String autoCreate = pick(system, env, file, "autoCreateDatabase");
        int portNumber;
        try {
            portNumber = port == null ? 3306 : Integer.parseInt(port.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("db.port must be a number, found: " + port, ex);
        }
        return new DatabaseConfig(host, portNumber, name, user, password,
                params, autoCreate == null || Boolean.parseBoolean(autoCreate.trim()), source);
    }

    private static Optional<Path> locateFile(Properties system, Map<String, String> env) {
        String explicit = system.getProperty("smartcare.config", env.get("SMARTCARE_CONFIG"));
        if (explicit != null && !explicit.isBlank()) {
            Path p = Paths.get(explicit.trim());
            if (Files.isRegularFile(p)) {
                return Optional.of(p);
            }
            System.err.println("smartcare.config points to a missing file: " + p.toAbsolutePath());
            return Optional.empty();
        }
        Path local = Paths.get(FILE_NAME);
        if (Files.isRegularFile(local)) {
            return Optional.of(local);
        }
        String home = system.getProperty("user.home");
        if (home != null) {
            Path user = Paths.get(home, ".smartcare", FILE_NAME);
            if (Files.isRegularFile(user)) {
                return Optional.of(user);
            }
        }
        return Optional.empty();
    }

    /** System property beats environment variable beats file (key {@code db.<name>}). */
    private static String pick(Properties system, Map<String, String> env, Properties file, String key) {
        String fromSystem = system.getProperty("smartcare.db." + key);
        if (fromSystem != null) {
            return fromSystem;
        }
        String envKey = "SMARTCARE_DB_" + key.replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase(java.util.Locale.ROOT);
        String fromEnv = env.get(envKey);
        if (fromEnv != null) {
            return fromEnv;
        }
        return file.getProperty("db." + key);
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    /** JDBC URL including the database name. */
    public String jdbcUrl() {
        return url(database);
    }

    /** JDBC URL without a database (used to create the database when it is missing). */
    public String serverUrl() {
        return url("");
    }

    private String url(String databaseName) {
        String base = "jdbc:mysql://" + host + ":" + port + "/" + databaseName;
        return params.isEmpty() ? base : base + "?" + params;
    }

    /** Same settings, different database (used by integration tests). */
    public DatabaseConfig withDatabase(String otherDatabase) {
        return new DatabaseConfig(host, port, otherDatabase, user, password, params, autoCreateDatabase, source);
    }

    /** True when the host is this computer (used to say "MySQL Server is not running"). */
    public boolean isLocalHost() {
        String h = host.toLowerCase(java.util.Locale.ROOT);
        return h.equals("localhost") || h.equals("127.0.0.1") || h.equals("::1") || h.equals("[::1]");
    }

    public String getHost() { return host; }
    public int getPort() { return port; }
    public String getDatabase() { return database; }
    public String getUser() { return user; }
    public String getPassword() { return password; }
    public String getParams() { return params; }
    public boolean isAutoCreateDatabase() { return autoCreateDatabase; }
    /** Where the settings came from (file path or "defaults"). */
    public String getSource() { return source; }
    public boolean hasUser() { return !user.isEmpty(); }

    /** Description without the password, safe to print. */
    @Override
    public String toString() {
        return "MySQL " + user + "@" + host + ":" + port + "/" + database + " (settings: " + source + ")";
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof DatabaseConfig)) {
            return false;
        }
        DatabaseConfig c = (DatabaseConfig) o;
        return port == c.port && host.equals(c.host) && database.equals(c.database) && user.equals(c.user)
                && password.equals(c.password) && params.equals(c.params);
    }

    @Override
    public int hashCode() {
        return Objects.hash(host, port, database, user, params);
    }
}
