package com.smartcare.service;

/**
 * Outcome of a staff operation that can be refused for a reason the user should see
 * (for example "Patient has an active appointment").
 */
public record OperationResult(boolean success, String message) {

    public static OperationResult ok(String message) {
        return new OperationResult(true, message);
    }

    public static OperationResult fail(String message) {
        return new OperationResult(false, message);
    }
}
