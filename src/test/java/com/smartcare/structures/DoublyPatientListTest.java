package com.smartcare.structures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartcare.model.Patient;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class DoublyPatientListTest {

    private static Patient p(String id, int score) {
        return new Patient(id, "Name " + id, "09171234567", "", "", 30, "Male", "x", "Routine", score);
    }

    private static List<String> ids(DoublyPatientList list) {
        return list.toList().stream().map(Patient::getId).collect(Collectors.toList());
    }

    @Test
    void ordersByScoreDescending() {
        DoublyPatientList list = new DoublyPatientList();
        list.add(p("A", 10));
        list.add(p("B", 100));
        list.add(p("C", 45));
        assertEquals(List.of("B", "C", "A"), ids(list));
    }

    @Test
    void equalScoresKeepArrivalOrder() throws InterruptedException {
        DoublyPatientList list = new DoublyPatientList();
        Patient first = p("first", 40);
        Thread.sleep(5);
        Patient second = p("second", 40);
        list.add(second);
        list.add(first);
        assertEquals(List.of("first", "second"), ids(list));
    }

    @Test
    void addingSameIdReplacesEntry() {
        DoublyPatientList list = new DoublyPatientList();
        list.add(p("A", 10));
        list.add(p("B", 50));
        Patient promoted = p("A", 100);
        list.add(promoted);
        assertEquals(List.of("A", "B"), ids(list));
        assertEquals(2, list.size());
        assertEquals(100, list.get("A").getPriorityScore());
    }

    @Test
    void removeUnlinksHeadMiddleAndTail() {
        DoublyPatientList list = new DoublyPatientList();
        list.add(p("A", 100));
        list.add(p("B", 50));
        list.add(p("C", 10));
        list.remove("B");
        assertEquals(List.of("A", "C"), ids(list));
        list.remove("A");
        list.remove("C");
        assertTrue(list.isEmpty());
        assertFalse(list.contains("A"));
        assertNull(list.get("C"));
        list.add(p("D", 1));
        assertEquals(List.of("D"), ids(list));
    }
}
