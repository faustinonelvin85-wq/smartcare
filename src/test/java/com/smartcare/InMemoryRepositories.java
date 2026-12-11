package com.smartcare;

import com.smartcare.config.AppConfig;
import com.smartcare.exception.DataAccessException;
import com.smartcare.model.Appointment;
import com.smartcare.model.AppointmentStatus;
import com.smartcare.model.AuditEntry;
import com.smartcare.model.DashboardStats;
import com.smartcare.model.Notification;
import com.smartcare.model.PasswordHash;
import com.smartcare.model.Patient;
import com.smartcare.model.Role;
import com.smartcare.model.UserAccount;
import com.smartcare.model.VisitNode;
import com.smartcare.repository.AuditLogRepository;
import com.smartcare.repository.ChangeSet;
import com.smartcare.repository.DataRepository;
import com.smartcare.repository.DataSnapshot;
import com.smartcare.repository.NotificationRepository;
import com.smartcare.repository.Repositories;
import com.smartcare.repository.SettingsRepository;
import com.smartcare.repository.UserRepository;
import com.smartcare.service.MetricsService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory stand-ins for the MySQL repositories, used by the unit tests so service logic can
 * be tested without a database. They behave like the database where it matters: rows are
 * copied (no shared objects with the services), foreign keys and the "one active booking per
 * doctor/date/time" rule are enforced, and a change set is applied all-or-nothing.
 */
public final class InMemoryRepositories {

    /** Patient rows (no visits) keyed by ID. */
    private final Map<String, Patient> patientRows = new LinkedHashMap<>();
    /** Appointment rows in booking order. */
    private final Map<String, String[]> appointmentRows = new LinkedHashMap<>();
    /** Visit rows per patient, oldest first. */
    private final Map<String, List<String[]>> visitRows = new HashMap<>();
    private final Map<String, String> settings = new HashMap<>();
    private final List<AuditEntry> audit = new ArrayList<>();
    private final List<Object[]> notifications = new ArrayList<>(); // id, type, msg, time, read, archived, apptId
    private final Map<Integer, UserAccount> users = new LinkedHashMap<>();
    private long nextNotificationId = 1001;
    private int nextUserId = 1;
    private String failApplyMessage;

    public InMemoryRepositories() {
        settings.put("next_patient_number", String.valueOf(AppConfig.FIRST_PATIENT_NUMBER));
        settings.put("next_booking_number", String.valueOf(AppConfig.FIRST_BOOKING_NUMBER));
        settings.put("max_failed_logins", "5");
        settings.put("lockout_minutes", "15");
        // Same seed accounts as database/smartcare_db.sql (PBKDF2, 120,000 iterations, must change).
        addUser("admin", "System Administrator", Role.ADMIN,
                new PasswordHash("xch3c2mBVDfmMG1AK4WgKraNt1OUBzs8x0PzzC5hADI=", "U21hcnRDYXJlRGVtb0FkbWluU2FsdA==",
                        120_000, "PBKDF2WithHmacSHA256"), true);
        addUser("patient", "Patient Kiosk", Role.PATIENT,
                new PasswordHash("gv+jAe6AnUScNKIXI0VGDBqECD2BfwPivXWd9n3Y6eQ=", "U21hcnRDYXJlRGVtb1BhdGllbnRTYWx0",
                        120_000, "PBKDF2WithHmacSHA256"), true);
    }

    /** Makes every following {@code apply} fail with this message (null to stop failing). */
    public void failApplyWith(String message) {
        this.failApplyMessage = message;
    }

    public Repositories repositories() {
        return new Repositories(clinic, notificationRepo, userRepo, auditRepo, settingsRepo);
    }

    public List<AuditEntry> auditEntries() {
        return new ArrayList<>(audit);
    }

    public int appointmentRowCount() {
        return appointmentRows.size();
    }

    public int patientRowCount() {
        return patientRows.size();
    }

    public int visitRowCount(String patientId) {
        return visitRows.getOrDefault(patientId, List.of()).size();
    }

    public String appointmentStatusRow(String id) {
        String[] row = appointmentRows.get(id);
        return row == null ? null : row[5];
    }

    public String setting(String key) {
        return settings.get(key);
    }

    /** Seeds the store with a legacy snapshot (as the migrator would). */
    public void seed(DataSnapshot s) {
        ChangeSet cs = new ChangeSet();
        Map<String, Patient> all = new LinkedHashMap<>(s.getPatients());
        for (Appointment a : s.getAppointments()) {
            all.putIfAbsent(a.getPatient().getId(), a.getPatient());
        }
        all.values().forEach(cs::insertPatient);
        s.getAppointments().forEach(cs::insertAppointment);
        for (Patient p : all.values()) {
            List<VisitNode> oldestFirst = new ArrayList<>();
            for (VisitNode n = p.getVisitHistoryHead(); n != null; n = n.getNext()) {
                oldestFirst.add(0, n);
            }
            if (!oldestFirst.isEmpty()) {
                cs.visitChange(new ChangeSet.VisitChange(p.getId(), 0, oldestFirst, null, null));
            }
        }
        cs.nextPatientNumber(s.getPatientSequence()).nextBookingNumber(s.getBookingSequence());
        try {
            applyChanges(cs);
        } catch (DataAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void addUser(String username, String fullName, Role role, PasswordHash hash, boolean mustChange) {
        int id = nextUserId++;
        users.put(id, new UserAccount(id, username, fullName, role, true, mustChange, 0, null, null, null, hash));
    }

    // ------------------------------------------------------------------ clinic

    private final DataRepository clinic = new DataRepository() {
        @Override
        public Optional<DataSnapshot> load() {
            synchronized (InMemoryRepositories.this) {
                Map<String, Patient> patients = new LinkedHashMap<>();
                for (Patient row : patientRows.values()) {
                    Patient p = Patient.fromStorage(row.getId(), row.getName(), row.getPhone(), row.getEmail(),
                            row.getLocation(), row.getAge(), row.getSex(), row.getSymptoms(), row.getPriorityCategory(),
                            row.getPriorityScore(), row.getArrival());
                    for (String[] v : visitRows.getOrDefault(p.getId(), List.of())) {
                        p.addVisit(new VisitNode(v[0], v[1], v[2]));
                    }
                    patients.put(p.getId(), p);
                }
                List<Appointment> list = new ArrayList<>();
                for (String[] r : appointmentRows.values()) {
                    list.add(new Appointment(r[0], patients.get(r[1]), r[2], LocalDate.parse(r[3]), r[4], r[6], r[5]));
                }
                return Optional.of(new DataSnapshot(list, patients,
                        Integer.parseInt(settings.get("next_patient_number")),
                        Integer.parseInt(settings.get("next_booking_number"))));
            }
        }

        @Override
        public void apply(ChangeSet changes) throws DataAccessException {
            applyChanges(changes);
        }

        @Override
        public DashboardStats dashboardStats(LocalDate today) {
            DataSnapshot s = load().orElseThrow();
            return MetricsService.calculate(s.getAppointments(), s.getPatients().size(), today);
        }

        @Override
        public List<String> searchPatientIds(String query, int limit) {
            String q = query.toLowerCase(Locale.ROOT);
            List<String> ids = new ArrayList<>();
            synchronized (InMemoryRepositories.this) {
                for (Patient p : patientRows.values()) {
                    if (p.getId().toLowerCase(Locale.ROOT).contains(q) || p.getName().toLowerCase(Locale.ROOT).contains(q)
                            || p.getPhone().contains(q)) {
                        ids.add(p.getId());
                    }
                }
            }
            return ids.subList(0, Math.min(limit, ids.size()));
        }
    };

    /** All-or-nothing: work on copies, then swap in. */
    private synchronized void applyChanges(ChangeSet cs) throws DataAccessException {
        if (failApplyMessage != null) {
            throw new DataAccessException(failApplyMessage);
        }
        Map<String, Patient> p = new LinkedHashMap<>(patientRows);
        Map<String, String[]> a = new LinkedHashMap<>(appointmentRows);
        Map<String, List<String[]>> v = new HashMap<>();
        visitRows.forEach((k, list) -> v.put(k, new ArrayList<>(list)));
        Map<String, String> s = new HashMap<>(settings);

        for (Patient x : cs.getInsertedPatients()) {
            if (p.containsKey(x.getId())) {
                throw new DataAccessException("Duplicate entry '" + x.getId() + "' for key 'patients.PRIMARY'");
            }
            p.put(x.getId(), row(x));
        }
        for (Patient x : cs.getUpdatedPatients()) {
            if (!p.containsKey(x.getId())) {
                throw new DataAccessException("Patient " + x.getId() + " no longer exists");
            }
            p.put(x.getId(), row(x));
        }
        for (String id : cs.getDeletedAppointmentIds()) {
            a.remove(id);
        }
        for (Appointment x : cs.getUpdatedAppointments()) {
            if (!a.containsKey(x.getId())) {
                throw new DataAccessException("Appointment " + x.getId() + " no longer exists");
            }
            a.put(x.getId(), row(x));
        }
        for (Appointment x : cs.getInsertedAppointments()) {
            if (a.containsKey(x.getId())) {
                throw new DataAccessException("Duplicate entry '" + x.getId() + "' for key 'appointments.PRIMARY'");
            }
            a.put(x.getId(), row(x));
        }
        for (String[] r : a.values()) {
            if (!p.containsKey(r[1])) {
                throw new DataAccessException("Cannot add or update a child row: a foreign key constraint fails (patient)");
            }
        }
        Map<String, String> slots = new HashMap<>();
        for (String[] r : a.values()) {
            if (AppointmentStatus.isActive(r[5]) && slots.put(r[2] + "|" + r[3] + "|" + r[4], r[0]) != null) {
                throw new DataAccessException("Duplicate entry for key 'appointments.uq_appointments_active_slot'");
            }
        }
        for (ChangeSet.VisitChange vc : cs.getVisitChanges()) {
            List<String[]> list = v.computeIfAbsent(vc.getPatientId(), k -> new ArrayList<>());
            for (int i = 0; i < vc.getRemoveNewest() && !list.isEmpty(); i++) {
                list.remove(list.size() - 1);
            }
            for (VisitNode n : vc.getAppendOldestFirst()) {
                list.add(new String[]{n.getDate(), n.getDiagnosis(), n.getTreatment(), vc.getAppointmentId()});
            }
        }
        for (String id : cs.getDeletedPatientIds()) {
            for (String[] r : a.values()) {
                if (r[1].equals(id)) {
                    throw new DataAccessException("Cannot delete or update a parent row: a foreign key constraint fails");
                }
            }
            p.remove(id);
            v.remove(id);
        }
        if (cs.getNextPatientNumber() != null) {
            s.put("next_patient_number", String.valueOf(cs.getNextPatientNumber()));
        }
        if (cs.getNextBookingNumber() != null) {
            s.put("next_booking_number", String.valueOf(cs.getNextBookingNumber()));
        }
        // commit
        patientRows.clear();
        patientRows.putAll(p);
        appointmentRows.clear();
        appointmentRows.putAll(a);
        visitRows.clear();
        visitRows.putAll(v);
        settings.clear();
        settings.putAll(s);
        audit.addAll(cs.getAuditEntries());
        for (ChangeSet.NotificationDraft n : cs.getNotifications()) {
            notifications.add(new Object[]{nextNotificationId++, n.type(), n.message(), LocalDateTime.now(), false, false,
                    n.appointmentId()});
        }
    }

    private static Patient row(Patient x) {
        return Patient.fromStorage(x.getId(), x.getName(), x.getPhone(), x.getEmail(), x.getLocation(), x.getAge(),
                x.getSex(), x.getSymptoms(), x.getPriorityCategory(), x.getPriorityScore(), x.getArrival());
    }

    private static String[] row(Appointment x) {
        return new String[]{x.getId(), x.getPatient().getId(), x.getDoctor(), x.getDate().toString(), x.getTime(),
                x.getStatus(), x.getConsultationType()};
    }

    // ------------------------------------------------------------------ notifications

    private final NotificationRepository notificationRepo = new NotificationRepository() {
        @Override
        public Notification add(String type, String message, Role recipient, String appointmentId) {
            synchronized (InMemoryRepositories.this) {
                long id = nextNotificationId++;
                LocalDateTime now = LocalDateTime.now();
                notifications.add(new Object[]{id, type, message, now, false, false, appointmentId});
                return new Notification("NOTIF-" + id, type, message, now, false);
            }
        }

        @Override
        public List<Notification> findInbox(Role recipient, int limit) {
            synchronized (InMemoryRepositories.this) {
                List<Notification> out = new ArrayList<>();
                for (int i = notifications.size() - 1; i >= 0 && out.size() < limit; i--) {
                    Object[] n = notifications.get(i);
                    if (!(Boolean) n[5]) {
                        out.add(new Notification("NOTIF-" + n[0], (String) n[1], (String) n[2], (LocalDateTime) n[3],
                                (Boolean) n[4]));
                    }
                }
                return out;
            }
        }

        @Override
        public int countUnread(Role recipient) {
            synchronized (InMemoryRepositories.this) {
                return (int) notifications.stream().filter(n -> !(Boolean) n[4] && !(Boolean) n[5]).count();
            }
        }

        @Override
        public boolean markRead(long id) {
            synchronized (InMemoryRepositories.this) {
                for (Object[] n : notifications) {
                    if ((Long) n[0] == id) {
                        n[4] = true;
                        return true;
                    }
                }
                return false;
            }
        }

        @Override
        public int markAllRead(Role recipient) {
            synchronized (InMemoryRepositories.this) {
                notifications.forEach(n -> n[4] = true);
                return notifications.size();
            }
        }

        @Override
        public int archiveAll(Role recipient) {
            synchronized (InMemoryRepositories.this) {
                notifications.forEach(n -> n[5] = true);
                return notifications.size();
            }
        }

        @Override
        public boolean delete(long id) {
            synchronized (InMemoryRepositories.this) {
                return notifications.removeIf(n -> (Long) n[0] == id);
            }
        }
    };

    // ------------------------------------------------------------------ users

    private final UserRepository userRepo = new UserRepository() {
        @Override
        public Optional<UserAccount> findByUsername(String username) {
            synchronized (InMemoryRepositories.this) {
                return users.values().stream().filter(u -> u.username().equalsIgnoreCase(username)).findFirst();
            }
        }

        @Override
        public Optional<UserAccount> findById(int id) {
            synchronized (InMemoryRepositories.this) {
                return Optional.ofNullable(users.get(id));
            }
        }

        @Override
        public List<UserAccount> findAll() {
            synchronized (InMemoryRepositories.this) {
                List<UserAccount> list = new ArrayList<>(users.values());
                list.sort(Comparator.comparing(UserAccount::username));
                return list;
            }
        }

        @Override
        public int countActiveAdmins() {
            synchronized (InMemoryRepositories.this) {
                return (int) users.values().stream().filter(u -> u.role() == Role.ADMIN && u.active()).count();
            }
        }

        @Override
        public UserAccount insert(UserAccount a, AuditEntry e) {
            synchronized (InMemoryRepositories.this) {
                int id = nextUserId++;
                UserAccount stored = new UserAccount(id, a.username(), a.fullName(), a.role(), a.active(),
                        a.mustChangePassword(), 0, null, null, a.patientId(), a.passwordHash());
                users.put(id, stored);
                audit.add(e);
                return stored;
            }
        }

        @Override
        public void updateProfile(UserAccount a, AuditEntry e) {
            synchronized (InMemoryRepositories.this) {
                UserAccount u = users.get(a.id());
                users.put(a.id(), new UserAccount(u.id(), u.username(), a.fullName(), a.role(), a.active(),
                        u.mustChangePassword(), u.failedAttempts(), u.lockedUntil(), u.lastLoginAt(), a.patientId(),
                        u.passwordHash()));
                audit.add(e);
            }
        }

        @Override
        public void updatePassword(int userId, PasswordHash hash, boolean mustChange, AuditEntry e) {
            synchronized (InMemoryRepositories.this) {
                UserAccount u = users.get(userId);
                users.put(userId, new UserAccount(u.id(), u.username(), u.fullName(), u.role(), u.active(), mustChange,
                        0, null, u.lastLoginAt(), u.patientId(), hash));
                audit.add(e);
            }
        }

        @Override
        public void recordFailedLogin(int userId, int failedAttempts, LocalDateTime lockedUntil, AuditEntry e) {
            synchronized (InMemoryRepositories.this) {
                UserAccount u = users.get(userId);
                users.put(userId, new UserAccount(u.id(), u.username(), u.fullName(), u.role(), u.active(),
                        u.mustChangePassword(), failedAttempts, lockedUntil, u.lastLoginAt(), u.patientId(), u.passwordHash()));
                audit.add(e);
            }
        }

        @Override
        public void recordSuccessfulLogin(int userId, LocalDateTime when, AuditEntry e) {
            synchronized (InMemoryRepositories.this) {
                UserAccount u = users.get(userId);
                users.put(userId, new UserAccount(u.id(), u.username(), u.fullName(), u.role(), u.active(),
                        u.mustChangePassword(), 0, null, when, u.patientId(), u.passwordHash()));
                audit.add(e);
            }
        }
    };

    // ------------------------------------------------------------------ audit / settings

    private final AuditLogRepository auditRepo = new AuditLogRepository() {
        @Override
        public void record(AuditEntry entry) {
            synchronized (InMemoryRepositories.this) {
                audit.add(entry);
            }
        }

        @Override
        public List<AuditEntry> findRecent(int limit, String filter) {
            synchronized (InMemoryRepositories.this) {
                List<AuditEntry> out = new ArrayList<>();
                for (int i = audit.size() - 1; i >= 0 && out.size() < limit; i--) {
                    AuditEntry e = audit.get(i);
                    if (filter == null || filter.isBlank() || e.action().contains(filter)
                            || (e.entityId() != null && e.entityId().contains(filter))) {
                        out.add(e);
                    }
                }
                return out;
            }
        }
    };

    private final SettingsRepository settingsRepo = key -> {
        synchronized (InMemoryRepositories.this) {
            return Optional.ofNullable(settings.get(key));
        }
    };
}
