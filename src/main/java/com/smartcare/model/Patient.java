package com.smartcare.model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * Patient domain entity.
 *
 * <p><b>Persistence compatibility:</b> instances are stored with Java serialization in
 * {@code smartcare-data.bin}. The package, class name, field names, field types and
 * {@link #serialVersionUID} must stay unchanged, otherwise existing data files can no
 * longer be read. Fields are private; access goes through getters and the few
 * mutators the service layer needs. (Removing {@code final} from a field does not change the
 * serialized form.)</p>
 *
 * <p><b>MySQL:</b> stored in table {@code patients}; the visit-history list is stored in
 * {@code visit_history}. {@link #fromStorage} rebuilds an instance from a database row.</p>
 */
public class Patient implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String id;
    private String name;
    private String phone;
    private String email;
    private String location;
    private String sex;
    private String symptoms;
    private String priorityCategory;
    private int age;
    private int priorityScore;
    /** Arrival time (FIFO tie-break). Microsecond precision, the same precision MySQL DATETIME(6) keeps. */
    private LocalDateTime arrival = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
    /** Head of the visit-history singly linked list (most recent visit first). */
    private VisitNode visitHistoryHead;

    /**
     * Creates a patient whose priority score is assigned later by the service layer
     * (see {@code PriorityPolicy}) when the booking is accepted.
     */
    public Patient(String id, String name, String phone, String email, String location, int age, String sex,
                   String symptoms, String priorityCategory) {
        this(id, name, phone, email, location, age, sex, symptoms, priorityCategory, 0);
    }

    /** Creates a patient with an explicit priority score. */
    public Patient(String id, String name, String phone, String email, String location, int age, String sex,
                   String symptoms, String priorityCategory, int priorityScore) {
        this.id = id;
        this.name = name;
        this.phone = phone;
        this.email = email;
        this.location = location;
        this.age = age;
        this.sex = sex;
        this.symptoms = symptoms;
        this.priorityCategory = priorityCategory;
        this.priorityScore = priorityScore;
    }

    /**
     * Rebuilds a stored patient (database row) including its original arrival time.
     * The visit history is added afterwards with {@link #addVisit}, oldest first.
     */
    public static Patient fromStorage(String id, String name, String phone, String email, String location, int age,
                                      String sex, String symptoms, String priorityCategory, int priorityScore,
                                      LocalDateTime arrival) {
        Patient p = new Patient(id, name, phone, email, location, age, sex, symptoms, priorityCategory, priorityScore);
        if (arrival != null) {
            p.arrival = arrival;
        }
        return p;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public String getLocation() { return location; }
    public String getSex() { return sex; }
    public String getSymptoms() { return symptoms; }
    public int getAge() { return age; }
    public String getPriorityCategory() { return priorityCategory; }
    public int getPriorityScore() { return priorityScore; }
    public LocalDateTime getArrival() { return arrival; }
    public VisitNode getVisitHistoryHead() { return visitHistoryHead; }

    /** Sets the queue category and its computed score together so they never disagree. */
    public void setPriority(String category, int score) {
        this.priorityCategory = category;
        this.priorityScore = score;
    }

    /** Replaces the editable registration details (staff "Edit patient"). The ID and arrival time never change. */
    public void updateDetails(String name, String phone, String email, String location, int age,
                              String sex, String symptoms) {
        this.name = name;
        this.phone = phone;
        this.email = email;
        this.location = location;
        this.age = age;
        this.sex = sex;
        this.symptoms = symptoms;
    }

    /** Prepends a visit to the visit-history linked list (newest first). */
    public void addVisit(VisitNode visit) {
        visit.setNext(visitHistoryHead);
        visitHistoryHead = visit;
    }

    /** Returns a deep copy, including the visit-history list. Used for undo snapshots. */
    public Patient copy() {
        Patient c = new Patient(id, name, phone, email, location, age, sex, symptoms,
                priorityCategory, priorityScore);
        c.arrival = arrival;
        c.visitHistoryHead = VisitNode.copyChain(visitHistoryHead);
        return c;
    }
}
