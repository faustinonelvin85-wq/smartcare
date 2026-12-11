package com.smartcare.exception;

/**
 * A database failure with a classified cause, so the UI can tell the user what went wrong
 * and how to fix it (server not running, wrong password, missing database, ...).
 *
 * <p>Created by {@code com.smartcare.database.DatabaseDiagnostics}. The message is already
 * written for people; {@link #getHint()} says how to fix it.</p>
 */
public class DatabaseException extends DataAccessException {

    private static final long serialVersionUID = 1L;

    /** What kind of problem occurred. */
    public enum Problem {
        /** The MySQL JDBC driver (mysql-connector-j) is not on the classpath. */
        MISSING_DRIVER,
        /** No database username was configured. */
        MISSING_CREDENTIALS,
        /** Connection refused on this computer: MySQL Server is not running (or uses another port). */
        SERVER_NOT_RUNNING,
        /** Connection refused by another computer. */
        CONNECTION_REFUSED,
        /** The host name could not be resolved. */
        UNKNOWN_HOST,
        /** The server did not answer in time. */
        TIMEOUT,
        /** Wrong username or password, or the account may not connect from this host. */
        ACCESS_DENIED,
        /** The configured database (schema) does not exist. */
        UNKNOWN_DATABASE,
        /** caching_sha2_password needs SSL or allowPublicKeyRetrieval=true. */
        PUBLIC_KEY_RETRIEVAL,
        /** The account lacks a privilege the operation needs. */
        PERMISSION_DENIED,
        /** A required table is missing. */
        SCHEMA_MISSING,
        /** A unique, foreign-key or check constraint rejected the change. */
        CONSTRAINT_VIOLATION,
        /** The connection was lost during an operation. */
        CONNECTION_LOST,
        /** Any other SQL execution error. */
        SQL_ERROR
    }

    private final Problem problem;
    private final String hint;

    public DatabaseException(Problem problem, String message, String hint, Throwable cause) {
        super(message, cause);
        this.problem = problem;
        this.hint = hint == null ? "" : hint;
    }

    public Problem getProblem() {
        return problem;
    }

    /** How to fix the problem (may be empty). */
    public String getHint() {
        return hint;
    }

    /** Message and hint together, for dialogs and logs. */
    public String describe() {
        return hint.isEmpty() ? getMessage() : getMessage() + "\n\n" + hint;
    }
}
