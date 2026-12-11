# Smart Care V1.0

**RHU Appointment Reservation and Patient Queue Management System**: a Java Swing desktop application for booking appointments, managing a priority-based patient queue and tracking appointment status at a Rural Health Unit. Data is stored in **MySQL 8.0**.

## Quick start (Windows 11 + NetBeans)

1. Install and start **MySQL Server 8.0** (the server, not only Workbench). → [docs/MYSQL_SETUP_GUIDE.md](docs/MYSQL_SETUP_GUIDE.md), steps 1–2
2. In **MySQL Workbench**, open and execute `database/smartcare_db.sql`. → step 4
3. (Recommended) Execute `database/create_app_user.sql` after replacing the password in it. → step 5
4. Copy `smartcare-db.properties.example` to `smartcare-db.properties` (same folder as `pom.xml`) and fill in `db.user` / `db.password`. → step 6
5. NetBeans → **File → Open Project** → this folder → right-click → **Build with Dependencies** → **Run Project (F6)**.
6. Sign in as **Admin** with `admin` / `admin123`. **You must choose a new password immediately** (see [Accounts](#accounts)).

If anything is wrong (server stopped, wrong password, database missing, driver missing) the application says exactly what and how to fix it, with **Retry** / **Exit** buttons.

## Technology stack

| Item | Value |
|---|---|
| Language | Java 17 (`maven.compiler.release` = 17; also runs on newer JDKs) |
| UI | Java Swing (unchanged look and navigation) |
| Build | Maven (`pom.xml`) |
| Database | MySQL 8.0, database `smartcare_db` (script: `database/smartcare_db.sql`) |
| JDBC driver | `com.mysql:mysql-connector-j:8.4.0` (runtime dependency) |
| Tests | JUnit 5: 54 unit tests + 11 MySQL integration tests |
| Main class | `com.smartcare.app.SmartCareApp` |

## Documentation

| Document | Contents |
|---|---|
| [docs/MYSQL_SETUP_GUIDE.md](docs/MYSQL_SETUP_GUIDE.md) | Install/start MySQL Server, Workbench, run the script, credentials, NetBeans, run, verify records, backup/restore, troubleshooting |
| [docs/DATABASE_SCHEMA.md](docs/DATABASE_SCHEMA.md) | Tables, columns, keys, constraints, indexes, relationships (ER diagram) |
| [docs/DATABASE_MIGRATION_GUIDE.md](docs/DATABASE_MIGRATION_GUIDE.md) | Importing an existing `smartcare-data.bin` into MySQL |
| [docs/SYSTEM_AUDIT_REPORT.md](docs/SYSTEM_AUDIT_REPORT.md) | Audit of the project before the MySQL work |
| [docs/IMPLEMENTATION_REPORT.md](docs/IMPLEMENTATION_REPORT.md) | What was changed and why, and the test results (what was and was not verified) |
| `docs/BUILD_REPORT.md`, `docs/MIGRATION_REPORT.md` | Reports from the earlier package refactoring (kept for history) |

## Folder structure

```
Smart_Care_V_1.0/
├── pom.xml                          Maven build (MySQL driver, resources, runnable jar)
├── nbactions.xml                    NetBeans Run/Debug configuration
├── smartcare-db.properties.example  copy to smartcare-db.properties and add your credentials
├── database/
│   ├── smartcare_db.sql             complete schema + seed data (run in MySQL Workbench)
│   └── create_app_user.sql          optional least-privilege MySQL account
├── docs/                            guides and reports (see above), screenshots/
└── src/
    ├── main/java/com/smartcare/
    │   ├── app/SmartCareApp              start-up: config → connect → schema → legacy import → load → login
    │   ├── config/                       AppConfig, ClinicCatalog, DatabaseConfig, ApplicationContext
    │   ├── database/                     DatabaseConnection, DatabaseDiagnostics, DatabaseInitializer,
    │   │                                 SqlScript, LegacyDataMigrator
    │   ├── model/                        Patient, Appointment, VisitNode, Notification, UserAccount,
    │   │                                 PasswordHash, AuditEntry, VisitRecord, DashboardStats, ...
    │   ├── repository/                   DataRepository, ChangeSet, NotificationRepository, UserRepository,
    │   │                                 AuditLogRepository, SettingsRepository, Repositories, DataSnapshot
    │   ├── repository/impl/              JdbcClinicRepository, JdbcPatientRepository, JdbcAppointmentRepository,
    │   │                                 JdbcVisitHistoryRepository, JdbcNotificationRepository,
    │   │                                 JdbcUserRepository, JdbcAuditLogRepository, JdbcSettingsRepository,
    │   │                                 SerializedFileDataStore (legacy file reader)
    │   ├── service/                      AppointmentService, PatientService, ClinicDataManager, ChangeSetBuilder,
    │   │                                 QueueService, NotificationService, MetricsService, AuthenticationService,
    │   │                                 UserService, AuditService, SessionManager, policies, validators
    │   ├── structures/                   DoublyPatientList, PatientPriorityOrder (unchanged)
    │   ├── ui/                           LoginFrame, MainFrame, panels/, components/, theme/
    │   ├── util/                         InputValidator, SecurityUtils, PasswordHasher
    │   └── exception/                    DataAccessException, DatabaseException
    └── test/java/com/smartcare/          unit tests, in-memory repositories, MySqlIntegrationTest
```

## Architecture

```
 ui ──► service ──► repository interfaces ──► repository.impl (JDBC, PreparedStatement) ──► MySQL smartcare_db
           │
           └──► structures (DoublyPatientList, heap via PriorityQueue, VisitNode linked list, hash tables)
```

- **MySQL is the system of record.** At start-up the records are loaded into the same data structures as before (patient hash table, appointment table, `VisitNode` linked lists, priority heap + `DoublyPatientList` queue), so the queue algorithm and DSA work exactly as in V1.0.
- **Every change is one SQL transaction.** A service validates and changes the records, then `ClinicDataManager.commit` computes *only the changed rows* (`ChangeSetBuilder`) and writes them with `INSERT` / `UPDATE` / `DELETE`, together with the audit-log row and the admin notification, in one transaction. On failure the transaction is rolled back **and** the in-memory change is undone. Nothing is ever deleted and re-inserted wholesale.
- **The database enforces integrity on its own:** foreign keys, `CHECK` constraints, ENUMs, unique IDs, and a unique index that makes it impossible to store two active bookings for the same doctor, date and time.
- **Role checks** stay in the services (ADMIN vs PATIENT); a session whose initial password has not been changed cannot run staff operations.
- **Credentials** are read from `smartcare-db.properties` / environment variables / `-D` properties, never from source code.

## Features by module

| Module | What it does (all stored in MySQL) |
|---|---|
| Booking (patients and staff) | Register patient + book in one transaction; priority score; conflict check (Java and DB) |
| Appointments (staff) | View/search/filter, call next patient, mark completed (records a visit), cancel, reschedule, adjust priority, **undo** (also undone in MySQL) |
| Patients page (staff) | Search (SQL `LIKE`, wildcards escaped), view details + appointments + visit history, edit, delete (only when no active bookings and no visit history) |
| Visit History page | All visits from the `VisitNode` linked lists, filterable |
| Reports page | "Today's Pulse" cards + summary, computed with SQL `COUNT`s |
| Notifications | Stored, newest first, unread count, mark read, mark all read, "Clear" archives them |
| Settings page | User accounts (add, edit name/role/enabled, reset password, unlock, change own password) and the audit log viewer |
| Patient status tracker | Patient ID **and** registered phone must match (unchanged) |

## Accounts

`database/smartcare_db.sql` creates two accounts with the classroom passwords of V1.0:

| Username | Initial password | Role |
|---|---|---|
| `admin` | `admin123` | ADMIN |
| `patient` | `patient123` | PATIENT (shared patient kiosk) |

> **First-login password change is mandatory.** Both accounts are stored with `must_change_password = 1`. After signing in, a dialog requires a new password (at least 8 characters, letters and digits, not containing the username) before any page opens; until then no staff operation is allowed even at service level. Change both passwords before using the system with anyone else.

- Passwords are stored as PBKDF2-HMAC-SHA256 hashes with a random 16-byte salt per account, 600,000 iterations (the seed hashes use 120,000 and are upgraded at the first sign-in). No plain-text password is stored or logged.
- 5 wrong passwords lock the account for 15 minutes (both values in `system_settings`). Administrators can unlock or reset a password in **Settings**.
- The last active administrator cannot be disabled or demoted, and administrators cannot disable themselves.

## Build and run from a terminal

```bash
mvn clean package          # compile, run tests, build target/smartcare-rhu-1.0-SNAPSHOT.jar + target/lib/
mvn exec:java              # run from Maven
java -jar target/smartcare-rhu-1.0-SNAPSHOT.jar   # run the jar (keep target/lib next to it)
```

Run the MySQL integration tests too (they use a separate database `smartcare_test` that they drop and recreate):

```bat
set SMARTCARE_TEST_DB_USER=root
set SMARTCARE_TEST_DB_PASSWORD=your-root-password
mvn test
```

Without `SMARTCARE_TEST_DB_USER` the integration tests are skipped and the 54 unit tests run with in-memory repositories.

## Existing `smartcare-data.bin`

Put the old file in the project folder and start the application: it is imported **once** (IDs, statuses, priorities, visit history and ID counters preserved), validated, verified and logged, and the original file is left untouched with an extra backup copy. Details: [docs/DATABASE_MIGRATION_GUIDE.md](docs/DATABASE_MIGRATION_GUIDE.md).

## Security notes and limitations

- Keep `smartcare-db.properties`, database backups, `smartcare-data.bin*` and `logs/` private; they are in `.gitignore`.
- Use a dedicated MySQL account with only `SELECT, INSERT, UPDATE, DELETE` on `smartcare_db` (`database/create_app_user.sql`).
- One running copy of the application per database is assumed: records are loaded into memory at start-up. A second copy would not see the first copy's changes until restarted (row updates that no longer match are refused rather than overwritten, and the unique slot index still blocks double bookings).
- The patient tracker (Patient ID + phone) is a classroom-grade check, not strong identity verification.
- This is an educational system. Do not store real patient records without a privacy/security review, encrypted backups and clinical oversight.
