package com.smartcare.model;

import java.io.Serializable;

/**
 * Node of the singly linked list that holds a patient's visit history.
 *
 * <p>Kept in the {@code model} package (not {@code structures}) because it is part of the
 * serialized {@link Patient} graph: moving or renaming it would break existing data files.</p>
 */
public class VisitNode implements Serializable {

    private static final long serialVersionUID = 1L;

    private String date;
    private String diagnosis;
    private String treatment;
    private VisitNode next;

    public VisitNode(String date, String diagnosis, String treatment) {
        this.date = date;
        this.diagnosis = diagnosis;
        this.treatment = treatment;
    }

    public String getDate() { return date; }
    public String getDiagnosis() { return diagnosis; }
    public String getTreatment() { return treatment; }
    public VisitNode getNext() { return next; }

    void setNext(VisitNode next) { this.next = next; }

    /** Returns a node-by-node copy of the list starting at {@code head} (null-safe). */
    static VisitNode copyChain(VisitNode head) {
        if (head == null) {
            return null;
        }
        VisitNode copyHead = new VisitNode(head.date, head.diagnosis, head.treatment);
        VisitNode tail = copyHead;
        for (VisitNode node = head.next; node != null; node = node.next) {
            tail.next = new VisitNode(node.date, node.diagnosis, node.treatment);
            tail = tail.next;
        }
        return copyHead;
    }
}
