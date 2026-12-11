package com.smartcare.structures;

import com.smartcare.model.Patient;

import java.util.Comparator;

/**
 * The single queue-ordering rule used by every patient queue: higher priority score
 * first, and among equal scores the earlier arrival first (FIFO).
 */
public final class PatientPriorityOrder {

    /** Orders patients by descending priority score, then ascending arrival time. */
    public static final Comparator<Patient> COMPARATOR =
            Comparator.comparingInt(Patient::getPriorityScore)
                    .reversed()
                    .thenComparing(Patient::getArrival);

    private PatientPriorityOrder() {
    }
}
