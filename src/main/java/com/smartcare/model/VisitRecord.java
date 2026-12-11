package com.smartcare.model;

/**
 * One visit-history entry together with its patient, for the Visit History page.
 * Built by walking each patient's {@link VisitNode} linked list.
 */
public record VisitRecord(String patientId, String patientName, String date, String diagnosis, String treatment) {
}
