# Implementation and Test Report: MySQL 8.0 Integration

Date: 2026-11-08. Starting point: `Smart_Care_V_1.0_refactored.zip` (audited in SYSTEM_AUDIT_REPORT.md).

## 1. Summary

MySQL 8.0 (`smartcare_db`) is now the only data store. Patients, appointments, visit history, notifications, users, audit logs, settings and ID counters are stored in normalized tables with foreign keys, constraints and indexes. Every change is written as a single JDBC transaction containing only the changed rows plus its audit-log row and notification. The Swing UI, theme, navigation, queue algorithm and custom data structures are preserved; the four placeholder pages (Patients, Visit History, Reports, Settings) were implemented with the existing look. A one-time, verified, duplicate-proof importer moves V1.0 `.bin` data into MySQL.

## 2. Key design decisions

| Decision | Reason |
|---|---|
| Keep the in-memory structures (patient `HashMap`, appointment `LinkedHashMap`, `VisitNode` lists, heap + `DoublyPatientList`) and load them from MySQL at start-up | The course requires these DSA; the queue order and behaviour stay identical. MySQL is the system of record |
| `ClinicDataManager.commit` computes a row-level `ChangeSet` (`ChangeSetBuilder`) between the pre-change copy and the new state | Proper `INSERT`/`UPDATE`/`DELETE` of changed rows only; no "delete all and re-insert"; every existing service method and **Undo** work without rewriting their logic |
| One transaction per action including audit + notification | No partial updates; a notification or audit row exists only if the change was stored |
| On database failure: rollback in MySQL **and** restore the in-memory copy | Memory and database never disagree (same guarantee V1.0 gave for the file) |
| Generated `active_slot` column with a UNIQUE index | The database itself prevents double booking (also across two running copies) |
| IDs kept as `P-1001` / `SC-2001` primary keys | Preserves V1.0 IDs and relationships during migration |
| Per-entity JDBC repositories with connection-scoped methods, coordinated by `JdbcClinicRepository` | Separation of concerns, all SQL in `repository.impl`, all with `PreparedStatement` |
| Single validated connection instead of a pool | Desktop, single user; reconnects automatically after a lost connection |
| Same SQL file for Workbench and for the app (packaged by Maven) | One source of truth; no copy can drift |
| Credentials from `smartcare-db.properties` / env / `-D` | Never in source code; example file without secrets |
| Seed accounts keep the V1.0 passwords but force a change at first login | Familiar for the class, but no permanent default credentials |
| Diagnostics walk the whole exception chain | Explain server-not-running / bad password / missing DB / missing driver / permissions / SQL errors in plain words |

## 3. Files

### New
| File | Purpose |
|---|---|
| `database/smartcare_db.sql` | Complete schema (9 tables, 1 view), indexes, constraints, seed data; idempotent |
| `database/create_app_user.sql` | Optional least-privilege account (`SELECT, INSERT, UPDATE, DELETE` only) |
| `smartcare-db.properties.example` | Configuration template without credentials |
| `config/DatabaseConfig` | Loads host/port/db/user/password/params from file, env, `-D`; validates names; never prints the password |
| `database/DatabaseConnection` | Driver check, connection open/validate/reconnect, `query` and `inTransaction` (commit/rollback) |
| `database/DatabaseDiagnostics` | Classifies failures (14 problem codes) with fix instructions |
| `database/DatabaseInitializer` | Creates the database if allowed, missing tables, seed rows, catalog doctors; checks schema version |
| `database/SqlScript` | Parses the SQL script (comments, quotes) |
| `database/LegacyDataMigrator` | `.bin` → MySQL import (validation, backup copy, one transaction, read-back verification, SHA-256 de-duplication, log file, CLI) |
| `exception/DatabaseException` | Database failure with problem code + hint |
| `model/AuditEntry`, `UserAccount`, `PasswordHash`, `VisitRecord` | New data types |
| `repository/ChangeSet`, `NotificationRepository`, `UserRepository`, `AuditLogRepository`, `SettingsRepository`, `Repositories` | Contracts |
| `repository/impl/JdbcClinicRepository`, `JdbcPatientRepository`, `JdbcAppointmentRepository`, `JdbcVisitHistoryRepository`, `JdbcNotificationRepository`, `JdbcUserRepository`, `JdbcAuditLogRepository`, `JdbcSettingsRepository`, `JdbcSupport` | SQL implementations |
| `service/ChangeSetBuilder` | Row-level diff |
| `service/UserService`, `AuditService`, `OperationResult` | User management, audit viewing |
| `util/PasswordHasher` | PBKDF2 hashing, verification, upgrade check, password policy |
| `ui/components/DataTable`, `PasswordChangeDialog` | Table with the schedule's look; password dialog |
| `ui/panels/PatientRecordsPanel`, `VisitHistoryPanel`, `ReportsPanel`, `SettingsPanel` | Replace the placeholder pages |
| Tests: `InMemoryRepositories`, `ChangeSetBuilderTest`, `PatientServiceTest`, `UserServiceTest`, `DatabaseConfigTest`, `SqlScriptTest`, `DatabaseDiagnosticsTest`, `MySqlIntegrationTest` | |

### Modified
| File | Change |
|---|---|
| `pom.xml` | `com.mysql:mysql-connector-j:8.4.0` (runtime); SQL script packaged as `db/smartcare_db.sql`; `maven-dependency-plugin` copies the driver to `target/lib`; jar manifest class path |
| `app/SmartCareApp` | Start-up: config → connect (Retry/Exit dialog with diagnosis) → schema → legacy import → load (refuses to start empty if loading fails) → login |
| `config/ApplicationContext` | Builds JDBC repositories; wires new services |
| `repository/DataRepository` | `load` + `apply(ChangeSet)` + SQL statistics + SQL patient search (was: save whole snapshot) |
| `repository/impl/SerializedFileDataStore` | No longer the live store; kept as the legacy reader (logic unchanged) |
| `service/ClinicDataManager` | Transaction pattern now writes a `ChangeSet`; undo writes its reverse; counters stored only when confirmed |
| `service/AppointmentService` | Each action carries its audit entry and notification into the same transaction |
| `service/PatientService` | Search (SQL), details, appointments of a patient, visit history, update, delete-when-permitted |
| `service/NotificationService` | MySQL instead of an `ArrayList`; delete one; "clear" archives |
| `service/AuthenticationService` | Users table, per-user salt, lockout, must-change-password, hash upgrade, audited sign-in/out |
| `service/SessionManager` | Holds user id/username; staff rights blocked until the initial password is changed; builds audit entries |
| `service/MetricsService` | Statistics from SQL `COUNT`s; in-memory calculation kept as fallback and cross-check |
| `model/Patient` | Storage factory (keeps arrival time), `updateDetails`; arrival truncated to microseconds (MySQL precision). Serialized form unchanged |
| `ui/LoginFrame` | Shows lockout / database messages; forces the password change dialog |
| `ui/MainFrame`, `ui/panels/AdminDashboardPanel` | Mount the four new pages; **fix**: Home "Live Patient Queue" was always empty (one component, two parents) and rows stretched |
| `util/SecurityUtils` | Exposes PBKDF2 derivation |
| `README.md`, `.gitignore`, `RUN_ON_WINDOWS.txt`, docs | Updated |

### Unchanged (verified by diff)
`DoublyPatientList`, `PatientPriorityOrder`, `QueueService`, `PriorityPolicy`, `AppointmentStatusPolicy`, `BookingValidator`, `InputValidator`, `Appointment`, `VisitNode`, `Theme`, all existing components, `BookingPanel`, `AppointmentsPanel`, `NotificationPanel`, `MetricsPanel`.

## 4. CRUD coverage

| Module | Create | Read | Update | Delete | Transaction contents |
|---|---|---|---|---|---|
| Patients | with booking | list, search (SQL), details, history | edit details (score recalculated) | when no active booking and no visits (cancelled bookings removed too) | patient row(s) + audit |
| Appointments | book | list, find, tracker | reschedule, status, cancel, priority, call next | via undo | appointment + patient + visits + counters + audit + notification |
| Visit history | on completion (linked to the appointment) | per patient, all | — | via undo | as above |
| Users | create (temporary password) | list | name, role, enabled, password, unlock | (disable instead of delete) | user row + audit |
| Notifications | with each action / stand-alone | inbox, unread count | read, all read | archive all, delete one | single statement |
| Audit logs | every action, sign-in events | viewer with filter | — | — | with the action |
| Dashboard | — | SQL COUNTs | — | — | — |

## 5. Tests executed

### Environment actually used
- Linux sandbox, OpenJDK 21.0.12, compiled with `--release 17`.
- **MySQL Server 8.0.46** (Ubuntu package), running locally.
- **Maven 3.9.11 offline.** This sandbox cannot reach Maven Central, so:
  - the plugins came from Ubuntu's packaged Maven repository, and the build ran with a temporary copy of `pom.xml` that differed **only in plugin/JUnit version numbers** (compiler 3.10.1, surefire 2.22.3, jar 3.3.0, resources 3.3.0, dependency 3.5.0, exec 3.1.0, JUnit 5.10.1). That temporary copy is not part of the deliverable.
  - **Connector/J 8.4.0** was built from Oracle's official `8.4.0` source tag (git), including Oracle's own post-compile instrumentation steps, and installed into the local repository under `com.mysql:mysql-connector-j:8.4.0`. It is the classic JDBC driver without the optional X DevAPI. On your machine Maven downloads the official binary.

### Results
| Check | Command / method | Result |
|---|---|---|
| Compile, Java 17 target | `javac --release 17 -Xlint:all,-serial,-this-escape` on all 86 main sources | 0 errors, 0 warnings |
| Maven lifecycle | `mvn clean package` (sandbox pom, offline) | **BUILD SUCCESS**; jar + `target/lib/mysql-connector-j-8.4.0.jar`; manifest `Class-Path: lib/mysql-connector-j-8.4.0.jar` |
| Unit tests (no database) | `mvn test` | **54 run, 0 failures, 0 errors** (integration class skipped) |
| Unit + MySQL integration tests | `mvn test` with `SMARTCARE_TEST_DB_USER` set | **65 run, 0 failures, 0 errors** |
| SQL script in MySQL | `mysql < database/smartcare_db.sql`, twice | No errors; second run changes nothing |
| Least-privilege account | account with only SELECT/INSERT/UPDATE/DELETE, start-up via `LegacyDataMigrator` CLI | Starts; DDL skipped because tables exist |

The 11 integration tests (`MySqlIntegrationTest`, real MySQL 8.0.46):

| Test | Verifies |
|---|---|
| `schemaAndSeedDataAreCreatedOnceAndRerunsChangeNothing` | Database auto-created, 9 tables + view, seeds, idempotent re-run |
| `allAppointmentOperationsPersistAcrossRestart` | Book ×4, reschedule, priority, cancel, call next, complete → **new connection/context** sees identical data, booking order, queue order, ID counters, arrival time to the microsecond, visit linked to appointment, 9 audit rows, 9 notifications, SQL stats = in-memory stats |
| `undoIsStoredInMySql` | Undo removes visit, restores statuses, deletes the booking; notification kept with link set to NULL |
| `patientUpdateSearchAndDeleteUseMySql` | Update stored, SQL search (name, phone, `%` treated literally), delete blocked then allowed, audit row |
| `databaseRejectsDoubleBookingEvenWhenJavaCheckIsBypassed` | Unique active-slot index → `CONSTRAINT_VIOLATION`, whole transaction rolled back; cancelled booking frees the slot |
| `failedTransactionLeavesNoPartialRowsInDatabaseOrMemory` | Insert fails mid-transaction (value too long) → 0 patients, 0 appointments, 0 notifications, 0 audit rows, memory rolled back; next booking works |
| `authenticationUsesHashedPasswordsAndLockout` | Forced change; hash ≠ password; 16-byte salt; 600,000 iterations; lockout after 5; audit rows |
| `notificationsAreStoredReadArchivedAndDeleted` | Newest first, read, delete, survive restart, archive |
| `legacyFileIsMigratedOnceWithIdsAndHistoryPreserved` | V1.0 fixture → 3 patients / 3 appointments / 1 visit, IDs & statuses & queue order & counters preserved, backup + log written, original unchanged (SHA-256), second run skipped, no duplicates |
| `migrationIsRolledBackWhenIdsAlreadyExist` | Conflicting IDs → nothing imported, no history row |
| `wrongPasswordAndMissingDatabaseAreExplained` | Real server: wrong password → ACCESS_DENIED; missing DB → explained |

### GUI end-to-end (real application, virtual display)
The packaged jar was started under Xvfb and driven through its real windows by a test harness (clicks on the actual buttons and fields; screenshots in `docs/screenshots/`).

| Scenario | Observed |
|---|---|
| First start with V1.0 `smartcare-data.bin` in the folder | "Legacy data imported: 3 patients, 3 appointments and 1 visit records"; original file SHA-256 unchanged; backup and log written |
| Admin sign-in `admin/admin123` | Password dialog appears; `short` rejected ("Use at least 8 characters."); a password containing "admin" rejected; valid one accepted |
| Dashboard | 3 / 2 / 1 / 0 and the Home **Live Patient Queue now lists the waiting patients** |
| Patients, details dialog, Visit History, Reports, Settings (users, audit log) | Data from MySQL as expected |
| Call Next Patient | "Now serving: Lola Basyang · priority score 40"; dashboard 3 / 1 / 1 / 0 |
| Patient kiosk sign-in → forced change → book "Juana Dela Cruz" via the form → tracker `P-1004 \| 09171112222` | "Saved! Booking SC-2004 • Patient ID: P-1004 … Priority score: 75"; tracker shows the row |
| Restart | Legacy file skipped (already imported); old admin password rejected; new one works; 4 appointments with all statuses as left |
| MySQL service stopped | Dialog "MySQL Server is not running on localhost:3306 (connection refused)" + Workbench/services.msc instructions, Retry/Exit |
| Wrong DB password | "MySQL rejected the username or password for 'smartcare_app'…" |
| No properties file | "No MySQL username is configured…" |
| Driver jar missing | "The MySQL JDBC driver (com.mysql.cj.jdbc.Driver) was not found…" |

Records were then checked directly in MySQL (`v_appointment_details`, `audit_logs`, `system_settings`, `visit_history`, `users`).

## 6. Not verified here (please check on your PC)

- **Maven Central artifacts and the exact plugin versions in `pom.xml`** (compiler 3.13.0, surefire 3.2.5, jar 3.4.2, dependency 3.6.1, exec 3.5.0, JUnit 5.10.2, Connector/J 8.4.0 binary). They could not be downloaded here. Run **Build with Dependencies** once; expected: `BUILD SUCCESS`, no test failures.
- **Windows 11, MySQL Installer, the MySQL80 service and Workbench screens.** Tested on Linux with MySQL 8.0.46; the SQL is standard MySQL 8.0 (the `CHECK` constraints need 8.0.16 or newer).
- **Apache NetBeans** itself (the project is a standard Maven project; `nbactions.xml` unchanged).
- **Windows look and feel**; screenshots show the Linux fallback look.
- **Your real `smartcare-data.bin`** — not included in the ZIP; only the V1.0 test fixture was migrated.
- Edit Patient and the user-management dialogs were exercised through the service layer (unit + integration tests), and their pages were opened in the GUI run, but those particular dialogs were not clicked through by the harness.

## 7. Known limitations

- One running copy per database is assumed (records are cached in memory). A second copy will not see changes until restarted; conflicting row updates are refused (`no longer exists` check) and double booking is still blocked by the unique index.
- Undo history is per session (as in V1.0); it is not kept across restarts.
- Visit records created by "Mark Completed" still say "Pending clinician entry" (V1.0 behaviour; there is no clinical notes screen).
- The Reports page shows the existing "Avg. wait —" card unchanged; there is no wait-time data to compute it.
