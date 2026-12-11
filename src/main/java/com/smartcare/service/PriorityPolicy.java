package com.smartcare.service;

import com.smartcare.model.PriorityCategory;

import java.util.Locale;

/**
 * Centralized, explainable priority scoring. This orders the queue; it is not a clinical
 * triage tool, and emergency symptoms must still be assessed by qualified staff.
 */
public final class PriorityPolicy {

    /** Patients at or above this age are treated as seniors even if booked as Routine. */
    public static final int SENIOR_AGE = 60;

    private PriorityPolicy() {
    }

    /** Returns the relative queue score for a category and age (higher is served first). */
    public static int score(String category, int age) {
        String c = category == null ? "routine" : category.trim().toLowerCase(Locale.ROOT);
        if (c.contains("emergency") || c.contains("life-threatening")) {
            return 100;
        }
        if (c.contains("urgent") || c.contains("high risk")) {
            return 75;
        }
        if (c.contains("pwd") || c.contains("disabil")) {
            return 50;
        }
        if (c.contains("pregnan")) {
            return 45;
        }
        if (c.contains("senior") || age >= SENIOR_AGE) {
            return 40;
        }
        return 10;
    }

    /**
     * Returns the canonical spelling of a known category (case-insensitive match),
     * or null if the category is not one of {@link PriorityCategory#ALL}.
     */
    public static String normalizeCategory(String category) {
        if (category == null) {
            return null;
        }
        for (String known : PriorityCategory.ALL) {
            if (known.equalsIgnoreCase(category.trim())) {
                return known;
            }
        }
        return null;
    }
}
