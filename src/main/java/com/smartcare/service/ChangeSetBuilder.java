package com.smartcare.service;

import com.smartcare.model.Appointment;
import com.smartcare.model.AppointmentStatus;
import com.smartcare.model.Patient;
import com.smartcare.model.VisitNode;
import com.smartcare.repository.ChangeSet;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Computes the row-level difference between the clinic records before and after an action,
 * so only changed rows are written ({@code INSERT} new, {@code UPDATE} changed,
 * {@code DELETE} removed) instead of rewriting everything.
 *
 * <p>Visit histories are singly linked lists that only grow at the head (a completed
 * appointment) or shrink at the head (undo). The builder compares the lists oldest-first and
 * emits "remove the newest N rows, then append these visits".</p>
 */
final class ChangeSetBuilder {

    private ChangeSetBuilder() {
    }

    static ChangeSet diff(Collection<Appointment> beforeAppointments, Map<String, Patient> beforePatients,
                          Collection<Appointment> afterAppointments, Map<String, Patient> afterPatients,
                          Integer recordedBy) {
        ChangeSet cs = new ChangeSet();

        // ---- patients
        for (Patient after : afterPatients.values()) {
            Patient before = beforePatients.get(after.getId());
            if (before == null) {
                cs.insertPatient(after);
            } else if (!samePatient(before, after)) {
                cs.updatePatient(after);
            }
        }
        for (String id : beforePatients.keySet()) {
            if (!afterPatients.containsKey(id)) {
                cs.deletePatient(id);
            }
        }

        // ---- appointments
        Map<String, Appointment> beforeById = new HashMap<>();
        for (Appointment a : beforeAppointments) {
            beforeById.put(a.getId(), a);
        }
        Map<String, Appointment> afterById = new HashMap<>();
        Map<String, String> completedNowByPatient = new HashMap<>();
        for (Appointment after : afterAppointments) {
            afterById.put(after.getId(), after);
            Appointment before = beforeById.get(after.getId());
            if (before == null) {
                cs.insertAppointment(after);
            } else if (!sameAppointment(before, after)) {
                cs.updateAppointment(after);
                if (AppointmentStatus.COMPLETED.equals(after.getStatus())
                        && !AppointmentStatus.COMPLETED.equals(before.getStatus())) {
                    completedNowByPatient.put(after.getPatient().getId(), after.getId());
                }
            }
        }
        for (String id : beforeById.keySet()) {
            if (!afterById.containsKey(id)) {
                cs.deleteAppointment(id);
            }
        }

        // ---- visit history (patients that still exist; deleted patients cascade in the database)
        for (Patient after : afterPatients.values()) {
            Patient before = beforePatients.get(after.getId());
            List<VisitNode> newList = oldestFirst(after.getVisitHistoryHead());
            List<VisitNode> oldList = before == null ? List.of() : oldestFirst(before.getVisitHistoryHead());
            int remove;
            List<VisitNode> append;
            if (isPrefix(oldList, newList)) {
                remove = 0;
                append = newList.subList(oldList.size(), newList.size());
            } else if (isPrefix(newList, oldList)) {
                remove = oldList.size() - newList.size();
                append = List.of();
            } else {
                remove = oldList.size();
                append = newList;
            }
            if (remove > 0 || !append.isEmpty()) {
                cs.visitChange(new ChangeSet.VisitChange(after.getId(), remove, new ArrayList<>(append),
                        append.isEmpty() ? null : completedNowByPatient.get(after.getId()), recordedBy));
            }
        }
        return cs;
    }

    static boolean samePatient(Patient a, Patient b) {
        return Objects.equals(a.getId(), b.getId())
                && Objects.equals(a.getName(), b.getName())
                && Objects.equals(a.getPhone(), b.getPhone())
                && Objects.equals(a.getEmail(), b.getEmail())
                && Objects.equals(a.getLocation(), b.getLocation())
                && a.getAge() == b.getAge()
                && Objects.equals(a.getSex(), b.getSex())
                && Objects.equals(a.getSymptoms(), b.getSymptoms())
                && Objects.equals(a.getPriorityCategory(), b.getPriorityCategory())
                && a.getPriorityScore() == b.getPriorityScore()
                && Objects.equals(a.getArrival(), b.getArrival());
    }

    static boolean sameAppointment(Appointment a, Appointment b) {
        return Objects.equals(a.getId(), b.getId())
                && Objects.equals(a.getPatient().getId(), b.getPatient().getId())
                && Objects.equals(a.getDoctor(), b.getDoctor())
                && Objects.equals(a.getDate(), b.getDate())
                && Objects.equals(a.getTime(), b.getTime())
                && Objects.equals(a.getConsultationType(), b.getConsultationType())
                && Objects.equals(a.getStatus(), b.getStatus());
    }

    /** The linked list from {@code head} (newest first) as a list, oldest first. */
    static List<VisitNode> oldestFirst(VisitNode head) {
        List<VisitNode> out = new ArrayList<>();
        for (VisitNode n = head; n != null; n = n.getNext()) {
            out.add(n);
        }
        Collections.reverse(out);
        return out;
    }

    private static boolean isPrefix(List<VisitNode> prefix, List<VisitNode> list) {
        if (prefix.size() > list.size()) {
            return false;
        }
        for (int i = 0; i < prefix.size(); i++) {
            if (!sameVisit(prefix.get(i), list.get(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameVisit(VisitNode a, VisitNode b) {
        return Objects.equals(a.getDate(), b.getDate())
                && Objects.equals(a.getDiagnosis(), b.getDiagnosis())
                && Objects.equals(a.getTreatment(), b.getTreatment());
    }
}
