# System Audit Report: Smart Care V1.0 (before MySQL integration)

Audit date: 2026-11-08. Scope: the uploaded `Smart_Care_V_1.0_refactored.zip`, inspected file by file **before** any change was made.

## 1. What was inspected

| Area | Files | Notes |
|---|---|---|
| Entry point | `app/SmartCareApp` | Builds `ApplicationContext`, loads data, opens `LoginFrame` |
| Composition root | `config/ApplicationContext`, `AppConfig`, `ClinicCatalog` | Constructor injection, one instance of every service |
| Models | `Patient`, `Appointment`, `VisitNode`, `Notification`, `DashboardStats`, `ActionLog`, `Role`, `AppointmentStatus`, `PriorityCategory` | `Patient`, `Appointment`, `VisitNode` are `Serializable` and form the `.bin` file format |
| Repository | `DataRepository` (save/load whole snapshot), `DataSnapshot`, `impl/SerializedFileDataStore` | Only persistence implementation |
| Services | `AppointmentService`, `PatientService`, `ClinicDataManager`, `QueueService`, `NotificationService`, `MetricsService`, `AuthenticationService`, `SessionManager`, `BookingValidator`, `PriorityPolicy`, `AppointmentStatusPolicy` | Business rules and role checks |
| Data structures | `DoublyPatientList`, `PatientPriorityOrder`, `java.util.PriorityQueue` in `QueueService`, `VisitNode` linked list, undo `Deque` in `ClinicDataManager`, patient `HashMap` | Course DSA requirements |
| UI | `LoginFrame`, `MainFrame`, 5 panels, 9 components, `Theme` | ~6,800 of the 10,464 lines |
| Build | `pom.xml`, `nbactions.xml`, `.gitignore` | No runtime dependencies; JUnit 5 test scope |
| Tests | 6 test classes, 28 tests, `legacy/smartcare-data-v1.0.bin` fixture | |
| Docs | `README.md`, `RUN_ON_WINDOWS.txt`, `docs/MIGRATION_REPORT.md`, `docs/BUILD_REPORT.md` | |
| Data files | Only the 1,408-byte test fixture. **No real `smartcare-data.bin` was in the ZIP** | The user's own data file is on their computer |

Baseline checks run here before changes: all 49 main sources compiled with `javac --release 17` (0 errors, 15 `this-escape` lint warnings); the 28 existing tests ran on JUnit Platform 1.9.1 / Jupiter 5.10.1: **28 passed, 0 failed**.

## 2. Existing architecture and dependencies

```
ui ──► service ──► repository (DataRepository) ──► SerializedFileDataStore ──► smartcare-data.bin
              └──► structures (DoublyPatientList, PatientPriorityOrder)
model and util are shared by every layer
```

- `ClinicDataManager` keeps the authoritative records **in memory** (`LinkedHashMap` appointments, `HashMap` patients, two ID counters) and writes the **entire** state to the file after every change (`commit` → `save(snapshot)`).
- Undo is a stack of full in-memory state copies.
- Dependencies: JDK only (Swing, `java.time`, `javax.crypto`). JUnit 5 for tests. **No JDBC driver, no database code, no configuration file.**

## 3. Findings

### 3.1 Temporary or in-memory storage

| Class | What is held | Persisted? |
|---|---|---|
| `ClinicDataManager` | appointments, patients, visit history, ID sequences | Yes, but only as one serialized blob rewritten on every change |
| `NotificationService` | all notifications (`ArrayList`) | **No – lost on every restart** |
| `AuthenticationService` | two hard-coded accounts (salt + hash constants in source) | **No account storage at all** |
| `ClinicDataManager` undo stack | pre-change copies | In memory (acceptable; undo is session-scoped) |
| `ActionLog` model | — | **Never used**; no audit trail exists |

### 3.2 Missing database connections
There is no database layer: no driver dependency, no connection class, no configuration, no SQL. `README.md` explicitly documents file storage.

### 3.3 Missing CRUD operations

| Module | Present | Missing |
|---|---|---|
| Patients | create (only as part of a booking), tracker lookup | **update, delete, search, view history** (the admin "Patients" page is a placeholder text) |
| Appointments | create, view, reschedule, status change (cancel/complete/in progress), priority change, conflict check | — (complete at service level) |
| Visit history | a visit node is added when an appointment is completed | **no way to view it** ("Visit History" page is a placeholder) |
| Users | demo login only | **create, update, role management, password change** |
| Notifications | add, list, mark read, mark all read, clear | **persistence**, delete/archive of one item |
| Audit logs | — | **everything** |
| Settings / Reports | — | sidebar pages are placeholders |

### 3.4 Missing tables and relationships
None exist. Required by the actual code: patients, appointments (→ patient, → doctor), visit history (→ patient, optionally → appointment), notifications, users, audit logs, settings (ID counters live in the file today), doctors (names are hard-coded in `ClinicCatalog` and stored as free text in every appointment), and a record of legacy-file migrations.

### 3.5 Duplicate or unnecessary code
- `MetricsService.calculate` re-implements `AppointmentStatus.isActive` inline (harmless).
- `ActionLog` is unused, and its Javadoc refers to `com.smartcare.service.UndoManager`, **which does not exist**.
- `HeaderPanel` and `MetricsPanel` are not mounted anywhere.
- Quick actions "+ Patient" and "+ Booking" open the same page (by design: patients are registered with a booking).

### 3.6 Compilation errors and potential runtime errors
- **No compilation errors.**
- Runtime/logic risks:
  1. Every change rewrites the whole file: O(total records) per click, and a crash between steps relies on the `.tmp`/`.bak` dance.
  2. If both the data file and its backup are unreadable, the app starts empty and the first booking **overwrites both**.
  3. `getLastPersistenceError()` keeps the last error until the next successful save, so an unrelated later validation failure can show a stale storage error.
  4. "Live Patient Queue" on the Home page is always empty (the same Swing component is added to two parents) – already noted in `docs/MIGRATION_REPORT.md`.
  5. `PatientService.appointmentsForCurrentSession()` is never reachable: no login ever sets a patient ID on the session.
  6. Two app instances on the same file overwrite each other's changes (last writer wins, silently).

### 3.7 Security
| # | Issue | Severity |
|---|---|---|
| S1 | Hard-coded demo credentials `admin/admin123`, `patient/patient123` (salts and hashes in source). Passwords can never be changed | High |
| S2 | No account lockout or failed-login tracking | Medium |
| S3 | No audit trail of who changed which record | Medium |
| S4 | Data file is unencrypted and readable by anyone with file access | Medium (inherent to local files) |
| S5 | Java deserialization of a local file. Mitigated well by an allow-list filter | Low |
| S6 | Patient tracker uses Patient ID + phone as the only check | Low (documented as classroom-grade) |
| S7 | PBKDF2 iterations 120,000; current OWASP guidance for PBKDF2-HMAC-SHA256 is 600,000 | Low |
| Good | Role checks are enforced in services, not only in the UI; PBKDF2 + constant-time comparison already used; input validation shared by UI and service | |

### 3.8 Incomplete features
Placeholder pages: **Patients**, **Reports**, **Visit History**, **Settings**. Notifications vanish on restart. No user management. Visit records are written with "Pending clinician entry" and cannot be viewed.

## 4. Classes that need modification, replacement or creation

| Class | Action | Reason |
|---|---|---|
| `pom.xml` | modify | add `com.mysql:mysql-connector-j`; package `database/smartcare_db.sql` as a resource |
| `repository/DataRepository` | modify | change from "save whole snapshot" to "load + apply one transactional change set" |
| `repository/impl/SerializedFileDataStore` | keep (narrowed) | becomes the legacy reader used by migration; no longer the live store |
| `service/ClinicDataManager` | modify | compute row-level changes (insert/update/delete) between the pre-change state and the new state and send them to the database in one transaction; keep the in-memory hash tables, undo stack and queue rebuild |
| `service/AppointmentService` | modify | attach audit + notification records to each change so they commit in the same transaction |
| `service/PatientService` | modify | add update, delete (when permitted), search (SQL), history |
| `service/NotificationService` | replace internals | read/write MySQL instead of an `ArrayList` |
| `service/AuthenticationService` | replace internals | users table, PBKDF2 per-user salt, lockout, first-login password change, hash upgrade |
| `service/MetricsService` | modify | statistics from SQL `COUNT`s (in-memory calculation kept as fallback and as a cross-check in tests) |
| `service/SessionManager` | modify | also hold the signed-in user's id and username (for audit logs) |
| `model/Patient` | modify | storage factory (restore arrival time) and `updateDetails`; serialized form unchanged |
| `config/ApplicationContext`, `app/SmartCareApp` | modify | build JDBC repositories, check the connection, initialize schema, migrate legacy file |
| `ui/LoginFrame` | modify | lockout / database messages, forced password change dialog |
| `ui/panels/AdminDashboardPanel`, `ui/MainFrame` | modify | replace the four placeholder pages with working pages (same theme) |
| **new** `config/DatabaseConfig` | create | credentials from a properties file / environment, never from source |
| **new** `database/DatabaseConnection`, `DatabaseDiagnostics`, `DatabaseInitializer`, `SqlScript`, `LegacyDataMigrator` | create | connectivity, error explanation, schema creation, migration |
| **new** `repository/impl/Jdbc*Repository` (clinic, patient, visit, appointment, notification, user, audit, settings) | create | SQL with `PreparedStatement` |
| **new** `service/UserService`, `service/AuditService` | create | user management and audit log viewing |
| **new** `ui/panels/PatientRecordsPanel`, `VisitHistoryPanel`, `ReportsPanel`, `SettingsPanel`, `ui/components/DataTable`, `ui/components/PasswordChangeDialog` | create | fill the placeholder pages |
| `DoublyPatientList`, `PatientPriorityOrder`, `QueueService`, `PriorityPolicy`, `AppointmentStatusPolicy`, `BookingValidator`, `InputValidator`, `Theme`, all components | **unchanged** | DSA and rules preserved |

## 5. Design decision: keep the in-memory DSA, make MySQL the system of record

Replacing the hash table, linked lists and heap with plain SQL queries would remove the course's required data structures. Instead:

1. On start-up the records are **loaded from MySQL** into the existing structures (patient `HashMap`, appointment `LinkedHashMap`, `VisitNode` linked lists, heap + `DoublyPatientList` queue).
2. Every change is first applied to the structures (exactly as before), then `ClinicDataManager` computes **only the rows that changed** and writes them with `INSERT` / `UPDATE` / `DELETE` in **one JDBC transaction** together with the audit-log and notification rows.
3. If the transaction fails it is rolled back in MySQL **and** the in-memory change is undone, so memory and database never disagree (the same guarantee the file version had).
4. MySQL constraints (foreign keys, unique active-slot index, ENUM/CHECK) enforce integrity independently of the Java checks.

The detailed result is in `IMPLEMENTATION_REPORT.md`.
