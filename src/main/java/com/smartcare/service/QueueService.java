package com.smartcare.service;

import com.smartcare.model.Appointment;
import com.smartcare.model.AppointmentStatus;
import com.smartcare.model.Patient;
import com.smartcare.structures.DoublyPatientList;
import com.smartcare.structures.PatientPriorityOrder;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Maintains the waiting-patient queue using two structures with the same ordering
 * ({@link PatientPriorityOrder}):
 * <ul>
 *   <li>a binary-heap {@link PriorityQueue} that yields the next patient to call in O(log n);</li>
 *   <li>a {@link DoublyPatientList} that holds the ordered waiting list for display, with O(1)
 *       membership checks used to skip stale heap entries.</li>
 * </ul>
 * The queue is always derivable from appointment states, so after any change that may
 * affect it the owner calls {@link #rebuild(Collection)}.
 *
 * <p>Access control is enforced by the calling services, not here.</p>
 */
public class QueueService {

    private final PriorityQueue<Patient> priorityQueue = new PriorityQueue<>(PatientPriorityOrder.COMPARATOR);
    private final DoublyPatientList activeQueue = new DoublyPatientList();

    /** Adds (or re-positions) a patient in both structures. */
    public synchronized void enqueue(Patient patient) {
        activeQueue.add(patient);
        priorityQueue.removeIf(p -> p.getId().equals(patient.getId()));
        priorityQueue.offer(patient);
    }

    /**
     * Rebuilds both structures from the authoritative appointment states: every patient
     * with at least one active (Scheduled/Rescheduled) appointment is queued once.
     */
    public synchronized void rebuild(Collection<Appointment> appointments) {
        activeQueue.clear();
        priorityQueue.clear();
        Set<String> queued = new HashSet<>();
        for (Appointment a : appointments) {
            if (AppointmentStatus.isActive(a.getStatus()) && queued.add(a.getPatient().getId())) {
                activeQueue.add(a.getPatient());
                priorityQueue.offer(a.getPatient());
            }
        }
    }

    /**
     * Returns the highest-priority waiting patient without removing it, discarding heap
     * entries for patients that are no longer in the waiting list. Null when empty.
     */
    public synchronized Patient peekNext() {
        while (!priorityQueue.isEmpty()) {
            Patient head = priorityQueue.peek();
            if (activeQueue.contains(head.getId())) {
                return head;
            }
            priorityQueue.poll();
        }
        return null;
    }

    /** Removes the patient from both structures. */
    public synchronized void remove(String patientId) {
        priorityQueue.removeIf(p -> p.getId().equals(patientId));
        activeQueue.remove(patientId);
    }

    /** Waiting patients in serving order (highest priority first). */
    public synchronized List<Patient> waitingPatients() {
        return activeQueue.toList();
    }
}
