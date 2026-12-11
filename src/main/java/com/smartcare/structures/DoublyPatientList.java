package com.smartcare.structures;

import com.smartcare.model.Patient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Priority-sorted doubly linked list of the patients currently waiting.
 *
 * <p>Nodes are kept in {@link PatientPriorityOrder} order (highest score first, FIFO among
 * equal scores). A hash index from patient ID to node gives O(1) membership checks,
 * lookups and removals; insertion is O(n) because it walks to the sorted position.</p>
 *
 * <p>All methods are synchronized so the list can be shared safely.</p>
 */
public class DoublyPatientList {

    private Node head;
    private Node tail;
    private final Map<String, Node> index = new HashMap<>();

    /**
     * Inserts the patient at its priority position, replacing any existing entry with the
     * same ID. A newcomer is placed after every patient that ranks the same or higher.
     */
    public synchronized void add(Patient patient) {
        remove(patient.getId());
        Node node = new Node(patient);
        Node cur = head;
        while (cur != null && PatientPriorityOrder.COMPARATOR.compare(cur.patient, patient) <= 0) {
            cur = cur.next;
        }
        if (cur == null) {
            // append at the tail
            if (tail == null) {
                head = node;
                tail = node;
            } else {
                tail.next = node;
                node.prev = tail;
                tail = node;
            }
        } else {
            // insert before cur
            node.next = cur;
            node.prev = cur.prev;
            if (cur.prev != null) {
                cur.prev.next = node;
            } else {
                head = node;
            }
            cur.prev = node;
        }
        index.put(patient.getId(), node);
    }

    /** Removes every patient. */
    public synchronized void clear() {
        head = null;
        tail = null;
        index.clear();
    }

    /** O(1) membership check by patient ID. */
    public synchronized boolean contains(String id) {
        return index.containsKey(id);
    }

    /** O(1) lookup by patient ID; returns null when not queued. */
    public synchronized Patient get(String id) {
        Node node = index.get(id);
        return node == null ? null : node.patient;
    }

    /** Number of queued patients. */
    public synchronized int size() {
        return index.size();
    }

    /** True when no patient is queued. */
    public synchronized boolean isEmpty() {
        return index.isEmpty();
    }

    /** Returns the patients from head (highest priority) to tail as a new list. */
    public synchronized List<Patient> toList() {
        List<Patient> out = new ArrayList<>();
        for (Node n = head; n != null; n = n.next) {
            out.add(n.patient);
        }
        return out;
    }

    /** O(1) unlink by patient ID; does nothing when the ID is not queued. */
    public synchronized void remove(String id) {
        Node node = index.remove(id);
        if (node == null) {
            return;
        }
        if (node.prev != null) {
            node.prev.next = node.next;
        } else {
            head = node.next;
        }
        if (node.next != null) {
            node.next.prev = node.prev;
        } else {
            tail = node.prev;
        }
    }

    private static final class Node {
        private final Patient patient;
        private Node prev;
        private Node next;

        private Node(Patient patient) {
            this.patient = patient;
        }
    }
}
