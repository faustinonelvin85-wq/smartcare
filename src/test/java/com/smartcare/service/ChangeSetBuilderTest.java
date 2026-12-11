package com.smartcare.service;

import static com.smartcare.TestData.appointment;
import static com.smartcare.TestData.patient;
import static com.smartcare.TestData.tomorrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcare.model.Appointment;
import com.smartcare.model.Patient;
import com.smartcare.model.VisitNode;
import com.smartcare.repository.ChangeSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The diff writes only what changed: no "delete everything and re-insert". */
class ChangeSetBuilderTest {

    @Test
    void unchangedRecordsProduceNoRows() {
        Patient p = patient("P-1001", "Maria Santos", "09171234567", "Routine", 30);
        Appointment a = appointment("SC-2001", p, "Dr. Santos", tomorrow(), "09:00 AM");
        Patient copy = p.copy();
        ChangeSet cs = ChangeSetBuilder.diff(List.of(a.copyWithPatient(copy)), Map.of(p.getId(), copy),
                List.of(a), Map.of(p.getId(), p), null);
        assertTrue(cs.hasNoRecordChanges(), cs.toString());
    }

    @Test
    void statusChangeIsOneUpdateAndCompletionAddsOneLinkedVisit() {
        Patient p = patient("P-1001", "Maria Santos", "09171234567", "Routine", 30);
        Appointment a = appointment("SC-2001", p, "Dr. Santos", tomorrow(), "09:00 AM");
        Patient other = patient("P-1002", "Jose Cruz", "09181234567", "Routine", 30);
        Appointment b = appointment("SC-2002", other, "Dr. Santos", tomorrow(), "09:30 AM");
        Patient beforeP = p.copy();
        Patient beforeOther = other.copy();
        List<Appointment> before = List.of(a.copyWithPatient(beforeP), b.copyWithPatient(beforeOther));

        a.setStatus("Completed");
        p.addVisit(new VisitNode("2026-11-08T10:00", "Pending", "Pending"));
        ChangeSet cs = ChangeSetBuilder.diff(before, Map.of("P-1001", beforeP, "P-1002", beforeOther),
                List.of(a, b), Map.of("P-1001", p, "P-1002", other), 7);

        assertEquals(1, cs.getUpdatedAppointments().size());
        assertEquals("SC-2001", cs.getUpdatedAppointments().get(0).getId());
        assertTrue(cs.getInsertedAppointments().isEmpty());
        assertTrue(cs.getUpdatedPatients().isEmpty());
        assertEquals(1, cs.getVisitChanges().size());
        ChangeSet.VisitChange v = cs.getVisitChanges().get(0);
        assertEquals(0, v.getRemoveNewest());
        assertEquals(1, v.getAppendOldestFirst().size());
        assertEquals("SC-2001", v.getAppointmentId());
        assertEquals(Integer.valueOf(7), v.getRecordedBy());
    }

    @Test
    void undoOfABookingDeletesItsRows() {
        Patient p = patient("P-1001", "Maria Santos", "09171234567", "Routine", 30);
        Appointment a = appointment("SC-2001", p, "Dr. Santos", tomorrow(), "09:00 AM");
        ChangeSet cs = ChangeSetBuilder.diff(List.of(a), Map.of(p.getId(), p), List.of(), Map.of(), null);
        assertEquals(List.of("SC-2001"), cs.getDeletedAppointmentIds());
        assertEquals(List.of("P-1001"), cs.getDeletedPatientIds());
        assertTrue(cs.getVisitChanges().isEmpty());
        assertNull(cs.getNextPatientNumber());
    }

    @Test
    void removedVisitIsDeletedFromTheNewestEnd() {
        Patient p = patient("P-1001", "Maria Santos", "09171234567", "Routine", 30);
        p.addVisit(new VisitNode("2026-01-01T09:00", "Flu", "Rest"));
        Patient withTwo = p.copy();
        withTwo.addVisit(new VisitNode("2026-02-01T09:00", "Cough", "Syrup"));
        ChangeSet cs = ChangeSetBuilder.diff(List.of(), Map.of(p.getId(), withTwo), List.of(), Map.of(p.getId(), p), null);
        assertEquals(1, cs.getVisitChanges().size());
        assertEquals(1, cs.getVisitChanges().get(0).getRemoveNewest());
        assertTrue(cs.getVisitChanges().get(0).getAppendOldestFirst().isEmpty());
    }
}
