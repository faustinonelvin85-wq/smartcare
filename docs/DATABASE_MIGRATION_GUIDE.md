# Migrating `smartcare-data.bin` to MySQL

## What was inspected

`SerializedFileDataStore` (formerly `DataStore`) writes, in this order: `ArrayList<Appointment>`, `HashMap<String, Patient>`, `int` next patient number, `int` next booking number, using Java serialization of `com.smartcare.model.Patient`, `Appointment` and `VisitNode` (`serialVersionUID = 1`). Each patient carries its visit history as a `VisitNode` linked list and its arrival time.

Everything in the file maps to tables:

| In the file | In MySQL |
|---|---|
| `Patient` (ID, name, phone, email, location, age, sex, symptoms, category, score, arrival) | `patients` (all fields, same ID) |
| `Patient.visitHistoryHead` linked list | `visit_history` rows (oldest first) |
| `Appointment` (ID, patient, doctor, date, time, type, status) | `appointments` (same ID; doctor → `doctors`; list order → `sort_order`) |
| next patient / booking number | `system_settings.next_patient_number / next_booking_number` |

The ZIP you sent contained **no real data file**, only the test fixture `src/test/resources/legacy/smartcare-data-v1.0.bin` (3 patients, 3 appointments, 1 visit, written by the original V1.0 build). Migration was tested with that fixture against MySQL 8.0 (see IMPLEMENTATION_REPORT.md). Your own file will be migrated on your computer.

## Automatic migration (recommended)

1. Finish the MySQL setup (MYSQL_SETUP_GUIDE.md steps 1–6). Use a **new, empty** `smartcare_db` (just created by the script).
2. Copy your `smartcare-data.bin` (and `smartcare-data.bin.bak` if you have it) into the project folder, next to `pom.xml`.
3. Run the application. Before the login window you will see **"Legacy data imported"** with the counts.

What happens:

1. The SHA-256 of the file is checked against `migration_history`. If this exact file was imported before, it is skipped (**no duplicates**, even if you leave the file there forever).
2. The file is read with the same allow-list filter and `.bak` fallback as V1.0. If it cannot be read, nothing is changed and the reason is shown.
3. Every record is **validated** first: known status and priority category, age 0–120, date/time readable, visit dates readable, no two active bookings for the same doctor/date/time, no duplicate IDs. Any problem → nothing is imported, the list of problems is shown.
4. A **backup copy** `smartcare-data.bin.pre-mysql-YYYYMMDD-HHMMSS.bak` is written next to it. **The original file is never modified, moved or deleted.**
5. In **one transaction**: checks that none of the IDs already exist in MySQL, inserts patients, appointments, visit history, sets the ID counters to `max(current, file)`, writes an audit row `LEGACY_MIGRATION`.
6. Still inside the transaction the rows are **read back and compared** (patients, appointments, visit counts per patient, priority, status, date). Any mismatch → rollback.
7. A `migration_history` row (counts + full log) is inserted and the transaction commits.
8. The log is printed to the console and written to `logs/migration-YYYYMMDD-HHMMSS.log`.

If anything fails, the transaction is rolled back, so MySQL is exactly as before, and the dialog **"Legacy data not imported"** explains why and where the log is.

## Manual migration (command line)

From the project folder (uses the same `smartcare-db.properties`):

```bat
mvn -q compile exec:java -Dexec.mainClass=com.smartcare.database.LegacyDataMigrator -Dexec.args="C:\path\to\smartcare-data.bin"
```

Or after `mvn package`:

```bat
java -cp "target\smartcare-rhu-1.0-SNAPSHOT.jar;target\lib\*" com.smartcare.database.LegacyDataMigrator C:\path\to\smartcare-data.bin
```

Exit code 0 = imported or already imported, 1 = not imported (see the log), 2 = database not usable.

## Checking the result

```sql
USE smartcare_db;
SELECT * FROM migration_history;
SELECT COUNT(*) FROM patients;  SELECT COUNT(*) FROM appointments;  SELECT COUNT(*) FROM visit_history;
SELECT * FROM v_appointment_details ORDER BY appointment_id;
SELECT * FROM system_settings WHERE setting_key LIKE 'next_%';
```

The counts must equal those in the dialog and the log. In the application, the queue order, statuses and visit histories are the same as in V1.0, and new bookings continue from the old numbers (e.g. after `P-1003`/`SC-2003` the next ones are `P-1004`/`SC-2004`).

## When migration is refused, and what to do

| Reason in the log | Why it is refused | Safe alternative |
|---|---|---|
| `Already in MySQL: patient P-1001` (or appointment) | The database already has records with the same IDs; importing would either overwrite them or change IDs | Back up the current database (MYSQL_SETUP_GUIDE §11). If its data is only test data, recreate an empty `smartcare_db` (`DROP DATABASE smartcare_db;` then run the script) and start the application again. If both sets are real, contact a developer: IDs must be renumbered deliberately |
| `unknown status` / `unknown priority category` | The file was edited or comes from another version | Fix the value in V1.0 and save, or ask a developer to map the value |
| `... are both active for Dr. X date time` | Two active bookings in the same slot (V1.0 prevented this, so the file was altered) | Cancel or reschedule one of them in V1.0, then migrate |
| `The file could not be read` | Damaged file or incompatible version | Try the `.bak` file: rename it to `smartcare-data.bin` (keep the damaged one elsewhere) |
| `This file was already imported` | Same SHA-256 already in `migration_history` | Nothing to do |

Nothing is ever silently discarded: the only records skipped without stopping are appointments without an ID or patient, which V1.0 itself ignored when loading; each one is logged as `WARN`.

## After migration

- Keep the original `.bin` and the `.pre-mysql-*.bak` copy in a private place until you have checked the data and made a MySQL backup. Then you may move them out of the project folder.
- The application no longer writes `.bin` files. Back up MySQL instead (MYSQL_SETUP_GUIDE §11).
- Notifications and undo history were never stored in the `.bin` file (V1.0 kept them in memory only), so there is nothing to migrate for them.
