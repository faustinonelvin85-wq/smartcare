package com.smartcare.exception;

/**
 * Thrown by the repository layer when application data cannot be saved or loaded.
 * Wraps the underlying I/O or deserialization failure as its cause.
 */
public class DataAccessException extends Exception {

    private static final long serialVersionUID = 1L;

    public DataAccessException(String message) {
        super(message);
    }

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
