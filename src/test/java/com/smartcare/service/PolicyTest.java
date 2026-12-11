package com.smartcare.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PolicyTest {

    @Test
    void priorityScoresMatchV1Rules() {
        assertEquals(100, PriorityPolicy.score("Emergency", 30));
        assertEquals(75, PriorityPolicy.score("Urgent", 30));
        assertEquals(50, PriorityPolicy.score("PWD", 30));
        assertEquals(45, PriorityPolicy.score("Pregnant", 30));
        assertEquals(40, PriorityPolicy.score("Senior citizen", 30));
        assertEquals(40, PriorityPolicy.score("Routine", 60));
        assertEquals(10, PriorityPolicy.score("Routine", 59));
        assertEquals(10, PriorityPolicy.score(null, 20));
    }

    @Test
    void categoriesAreNormalized() {
        assertEquals("Senior citizen", PriorityPolicy.normalizeCategory("  SENIOR CITIZEN "));
        assertNull(PriorityPolicy.normalizeCategory("VIP"));
        assertNull(PriorityPolicy.normalizeCategory(null));
    }

    @Test
    void statusTransitionsFollowV1Rules() {
        assertTrue(AppointmentStatusPolicy.isValidTransition("Scheduled", "In Progress"));
        assertTrue(AppointmentStatusPolicy.isValidTransition("Scheduled", "Cancelled"));
        assertFalse(AppointmentStatusPolicy.isValidTransition("Rescheduled", "Rescheduled"));
        assertTrue(AppointmentStatusPolicy.isValidTransition("In Progress", "Completed"));
        assertFalse(AppointmentStatusPolicy.isValidTransition("Scheduled", "Completed"));
        assertFalse(AppointmentStatusPolicy.isValidTransition("Completed", "Cancelled"));
        assertFalse(AppointmentStatusPolicy.isValidTransition("Cancelled", "Scheduled"));
        assertEquals("In Progress", AppointmentStatusPolicy.canonical("in progress"));
        assertNull(AppointmentStatusPolicy.canonical("done"));
    }
}
