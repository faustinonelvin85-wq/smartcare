# MySQL Setup Guide (Windows 11, MySQL 8.0, NetBeans)

> **MySQL Server vs MySQL Workbench.** *MySQL Server* is the database program that stores the data and must be running (Windows service, usually named **MySQL80**, port **3306**). *MySQL Workbench* is only a client window for looking at the server and running SQL. The Smart Care application connects to the **server**; Workbench does not need to be open while the application runs.

## 1. Install MySQL Server 8.0 (skip if already installed)

1. Download **MySQL Installer for Windows** from https://dev.mysql.com/downloads/installer/ .
2. Choose **Custom** (or *Developer Default*) and make sure these are selected: **MySQL Server 8.0.x** and **MySQL Workbench 8.0.x**.
3. *Type and Networking*: Config Type **Development Computer**, TCP/IP **port 3306**, keep "Open Windows Firewall port" as you prefer (local use does not need it).
4. *Authentication Method*: keep **Use Strong Password Encryption** (caching_sha2_password).
5. *Accounts and Roles*: set a strong **root** password and write it down.
6. *Windows Service*: keep **Configure MySQL Server as a Windows Service**, name **MySQL80**, **Start the MySQL Server at System Startup** ticked.
7. Finish the installer.

## 2. Make sure MySQL Server is running

Any one of these:

- **Services app:** press `Win + R`, type `services.msc`, Enter → find **MySQL80** → *Status* must be **Running**. If not: right-click → **Start**. (Startup type *Automatic* starts it with Windows.)
- **Command prompt as administrator:** `net start MySQL80`
- **Workbench:** open your local connection → **Server → Startup/Shutdown** → **Start Server**.

If the application shows *"MySQL Server is not running on localhost:3306 (connection refused)"*, this step is the fix.

## 3. Open MySQL Workbench

1. Start **MySQL Workbench**.
2. Under *MySQL Connections* click **Local instance MySQL80** (or create one: `+` → Hostname `127.0.0.1`, Port `3306`, Username `root`).
3. Enter the root password. A query tab opens.

## 4. Create the database and tables

1. **File → Open SQL Script…** → select `database/smartcare_db.sql` from the project folder.
2. Click the **lightning bolt** (*Execute the selected portion of the script or everything*, `Ctrl+Shift+Enter`).
3. The *Output* panel should show only green ticks. Click the refresh icon in the *Navigator → Schemas* panel: **smartcare_db** appears with 9 tables and 1 view.

The script is safe to run again: it uses `CREATE TABLE IF NOT EXISTS` and `INSERT IGNORE`, so it never deletes or overwrites data.

What it creates: tables `system_settings`, `doctors`, `patients`, `users`, `appointments`, `visit_history`, `notifications`, `audit_logs`, `migration_history`; view `v_appointment_details`; seed rows (settings, the three doctors, the two initial accounts). See [DATABASE_SCHEMA.md](DATABASE_SCHEMA.md).

## 5. Create an application account (recommended)

Using `root` in the application works but gives it more power than it needs.

1. Open `database/create_app_user.sql` in Workbench.
2. Replace both `CHANGE_ME_Strong#Password1` with your own password.
3. Execute. The last result shows the grants: `SELECT, INSERT, UPDATE, DELETE ON smartcare_db.*`.

This account cannot create or drop tables. That is fine: the tables already exist after step 4. (If you skip step 4 and let the application create the database, the configured account needs `CREATE` privileges — use root once, then switch.)

## 6. Configure the credentials (outside the source code)

1. In the project folder (where `pom.xml` is), copy `smartcare-db.properties.example` to **`smartcare-db.properties`**.
2. Edit it:

```properties
db.host=localhost
db.port=3306
db.name=smartcare_db
db.user=smartcare_app
db.password=your-password-from-step-5
```

Other ways (they override the file): environment variables `SMARTCARE_DB_USER`, `SMARTCARE_DB_PASSWORD`, `SMARTCARE_DB_HOST`, `SMARTCARE_DB_PORT`, `SMARTCARE_DB_NAME`; or JVM options `-Dsmartcare.db.user=...`; or a file elsewhere via `-Dsmartcare.config=C:\path\file.properties`; or `%USERPROFILE%\.smartcare\smartcare-db.properties`.

`smartcare-db.properties` is in `.gitignore`. Do not put it in a ZIP you share.

## 7. Open the Maven project in Apache NetBeans

1. Install **JDK 17** (or newer) and Apache NetBeans.
2. **File → Open Project…** → select the `Smart_Care_V_1.0` folder (it shows the Maven icon) → **Open Project**.
3. Right-click the project → **Properties → Build → Compile** → *Java Platform*: JDK 17 or newer.

## 8. Download dependencies

Internet is needed once. Right-click the project → **Build with Dependencies** (or **Clean and Build**). Maven downloads `com.mysql:mysql-connector-j:8.4.0`, JUnit and the Maven plugins. The *Output* window should end with `BUILD SUCCESS` and `Failures: 0, Errors: 0` (the MySQL integration test class is reported as skipped unless you enable it, see the README).

If the application later says *"The MySQL JDBC driver (com.mysql.cj.jdbc.Driver) was not found"*, this step did not complete.

## 9. Run the application

- NetBeans: **Run Project** (`F6`). The working directory is the project folder, so `smartcare-db.properties` is found there.
- Terminal: `mvn exec:java`, or `java -jar target\smartcare-rhu-1.0-SNAPSHOT.jar` (keep `target\lib` next to the jar).

The console shows, for example:

```
SmartCare: using MySQL smartcare_app@localhost:3306/smartcare_db (settings: C:\...\smartcare-db.properties)
SmartCare: database ready (schema up to date)
```

Sign in as **Admin** with `admin` / `admin123` and choose a new password when asked. Do the same for the `patient` account the first time you use the patient view.

## 10. Verify the records in MySQL Workbench

After booking an appointment in the application, run in Workbench:

```sql
USE smartcare_db;
SELECT * FROM v_appointment_details;                        -- appointments with patient and doctor names
SELECT patient_id, full_name, phone, priority_category, priority_score FROM patients;
SELECT * FROM visit_history ORDER BY visit_datetime DESC;
SELECT notification_id, notification_type, message, is_read, is_archived FROM notifications ORDER BY notification_id DESC;
SELECT created_at, username, action, entity_id, details FROM audit_logs ORDER BY audit_id DESC LIMIT 20;
SELECT username, role, must_change_password, failed_login_attempts, locked_until FROM users;
SELECT * FROM system_settings;                              -- next_patient_number / next_booking_number
```

Close and reopen the application: everything is still there.

## 11. Back up and restore

**Workbench (graphical):**
- Backup: **Server → Data Export** → tick `smartcare_db` → *Export to Self-Contained File* → choose a file, e.g. `smartcare_db_2026-11-08.sql` → tick *Include Create Schema* → **Start Export**.
- Restore: **Server → Data Import** → *Import from Self-Contained File* → choose the file → *Default Target Schema* `smartcare_db` → **Start Import**.

**Command line** (`mysqldump` is in `C:\Program Files\MySQL\MySQL Server 8.0\bin`):

```bat
mysqldump -u root -p --single-transaction --routines --databases smartcare_db > smartcare_db_backup.sql
mysql -u root -p < smartcare_db_backup.sql
```

`--single-transaction` takes a consistent copy while the application is running. Store backups somewhere private: they contain patient data and password hashes. Close the application before a restore.

## Troubleshooting

| Message in the application | Cause | Fix |
|---|---|---|
| MySQL Server is not running on localhost:3306 (connection refused) | MySQL80 service stopped, or a different port | Step 2; or set `db.port` |
| The connection to host:3306 was refused | Remote server not reachable | Check the server, port and firewall |
| The database host '…' could not be found | Typo in `db.host` | Use `localhost` for this computer |
| MySQL rejected the username or password | Wrong `db.user` / `db.password` | Step 6; test the same account in Workbench |
| The database 'smartcare_db' does not exist | Script not executed | Step 4 |
| The MySQL account may not use the database 'smartcare_db' | Missing grants (or DB missing) | Step 4 then step 5 |
| MySQL needs SSL or public key retrieval | Server without SSL + caching_sha2_password | Add `&allowPublicKeyRetrieval=true` to `db.params` |
| No MySQL username is configured | `smartcare-db.properties` missing | Step 6 (file must be next to `pom.xml`) |
| The MySQL JDBC driver … was not found | Dependencies not downloaded / `target\lib` missing | Step 8 |
| A SmartCare table is missing | Partial schema | Step 4 (safe to re-run) |
| Sign-in: "account is locked" | 5 wrong passwords | Wait 15 minutes or unlock in Settings (another admin) |

Every message dialog has **Retry** (after fixing) and **Exit**.
