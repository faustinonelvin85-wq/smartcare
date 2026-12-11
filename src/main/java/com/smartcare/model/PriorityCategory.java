package com.smartcare.model;

import java.util.List;

/**
 * Queue priority categories offered to patients and staff.
 *
 * <p>Persisted as plain strings inside {@link Patient}. Scoring rules live in
 * {@code com.smartcare.service.PriorityPolicy}.</p>
 */
public final class PriorityCategory {

    public static final String ROUTINE = "Routine";
    public static final String SENIOR_CITIZEN = "Senior citizen";
    public static final String PWD = "PWD";
    public static final String PREGNANT = "Pregnant";
    public static final String URGENT = "Urgent";
    public static final String EMERGENCY = "Emergency";

    /** All categories in display order. */
    public static final List<String> ALL = List.of(ROUTINE, SENIOR_CITIZEN, PWD, PREGNANT, URGENT, EMERGENCY);

    private PriorityCategory() {
    }
}
