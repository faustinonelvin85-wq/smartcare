package com.smartcare.database;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Reads {@code database/smartcare_db.sql} and splits it into single statements.
 *
 * <p>The splitter understands {@code --} and {@code #} line comments, block comments and quoted
 * strings, which is everything the SmartCare script uses (it contains no stored routines and no
 * {@code DELIMITER} commands).</p>
 */
public final class SqlScript {

    /** Classpath location of the packaged script (copied there by pom.xml). */
    public static final String RESOURCE = "/db/smartcare_db.sql";
    /** Project-relative location of the script (fallback when running from source). */
    public static final String PROJECT_FILE = "database/smartcare_db.sql";

    private final List<String> statements;

    private SqlScript(List<String> statements) {
        this.statements = Collections.unmodifiableList(statements);
    }

    /** Loads the SmartCare schema script from the classpath, or from the project folder. */
    public static SqlScript loadSchema() throws IOException {
        try (InputStream in = SqlScript.class.getResourceAsStream(RESOURCE)) {
            if (in != null) {
                return parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        Path file = Paths.get(PROJECT_FILE);
        if (Files.isRegularFile(file)) {
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        }
        throw new IOException("SQL script not found on the classpath (" + RESOURCE + ") or at " + file.toAbsolutePath());
    }

    /** Splits SQL text into statements (without trailing semicolons, comments removed). */
    public static SqlScript parse(String sql) {
        List<String> out = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int n = sql.length();
        char quote = 0;
        for (int i = 0; i < n; i++) {
            char c = sql.charAt(i);
            char next = i + 1 < n ? sql.charAt(i + 1) : '\0';
            if (quote != 0) {
                current.append(c);
                if (c == '\\' && quote != '`' && i + 1 < n) {
                    current.append(next);
                    i++;
                } else if (c == quote) {
                    if (next == quote) {           // doubled quote inside a string
                        current.append(next);
                        i++;
                    } else {
                        quote = 0;
                    }
                }
                continue;
            }
            if (c == '\'' || c == '"' || c == '`') {
                quote = c;
                current.append(c);
            } else if ((c == '-' && next == '-' && (i + 2 >= n || Character.isWhitespace(sql.charAt(i + 2))))
                    || c == '#') {
                while (i < n && sql.charAt(i) != '\n') {
                    i++;
                }
                current.append('\n');
            } else if (c == '/' && next == '*') {
                int end = sql.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 1;
                current.append(' ');
            } else if (c == ';') {
                addStatement(out, current);
            } else {
                current.append(c);
            }
        }
        addStatement(out, current);
        return new SqlScript(out);
    }

    private static void addStatement(List<String> out, StringBuilder current) {
        String s = current.toString().trim();
        if (!s.isEmpty()) {
            out.add(s);
        }
        current.setLength(0);
    }

    /** All statements in order. */
    public List<String> statements() {
        return statements;
    }

    /**
     * Statements the application runs against its configured database: {@code CREATE DATABASE} and
     * {@code USE} are skipped because the application already connects to the right database.
     */
    public List<String> applicationStatements() {
        List<String> out = new ArrayList<>();
        for (String s : statements) {
            String head = s.toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (head.startsWith("CREATE DATABASE") || head.startsWith("CREATE SCHEMA") || head.startsWith("USE ")) {
                continue;
            }
            out.add(s);
        }
        return out;
    }

    /** True for schema-changing statements (CREATE TABLE / VIEW, ALTER). */
    public static boolean isDdl(String statement) {
        String head = statement.toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
        return head.startsWith("CREATE ") || head.startsWith("ALTER ") || head.startsWith("DROP ");
    }
}
