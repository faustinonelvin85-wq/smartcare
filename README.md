# Smart Care V1.0

**RHU Appointment Reservation and Patient Queue Management System** — a Java Swing desktop application for booking appointments, managing a priority-based patient queue and tracking appointment status at a Rural Health Unit. Data is stored in **MySQL 8.0**.

![Admin dashboard](docs/screenshots/03-admin-dashboard.png)

This repository is a **ready-to-run bundle**: it already contains the compiled application (`target/`) and a bundled **Java 17 runtime** (`vendor/jre17`), so on Windows the people who download it **do not need to install Java, Maven or NetBeans**. The only thing they must install is **MySQL Server 8.0**.

> **Platform support:** the bundled runtime (`vendor/jre17`) is **Windows-only**. On **macOS** (including MacBook Air, Intel or Apple Silicon) and Linux, the same prebuilt JAR runs with the computer's own **JDK 17+** — see [macOS / Linux instructions](#macos-and-linux-including-macbook-air).

---

## Run it from the GitHub ZIP (Windows 10/11, no coding needed)

### Requirements

| Requirement | Notes |
|---|---|
| Windows 10 or 11 (64-bit) | The bundled runtime is a Windows JRE. |
| MySQL Server 8.0 **running** | MySQL Workbench alone is not enough; the *Server* must be installed and the `MySQL80` service started. |
| ~300 MB free disk space | After extracting the ZIP. |
| Java / Maven / NetBeans | **Not required** — Java 17 is bundled. |

### Step 1 — Download and extract

1. On this GitHub page click **Code ▾ → Download ZIP**.
2. Right-click the downloaded ZIP → **Properties** → tick **Unblock** → **OK** *(only if Windows shows the Unblock checkbox)*.
3. Right-click the ZIP → **Extract All…** and extract it to a normal folder
   (for example `C:\SmartCare`). **Do not run anything from inside the ZIP preview** — all folders must be extracted.
4. Open the extracted folder. You should see `START_HERE.bat`, `vendor\`, `target\`, `database\` and `docs\`.

### Step 2 — Install and start MySQL Server 8.0

* Install **MySQL Server 8.0** (and optionally Workbench) from the
  [MySQL Installer](https://dev.mysql.com/downloads/installer/).
* Make sure the Windows service **MySQL80** is **Running**:
  press `Win + R` → type `services.msc` → find `MySQL80` → right-click → **Start**.
* The application can create the `smartcare_db` database and its tables automatically,
  as long as the MySQL account you use is allowed to create them.

Detailed guide: [docs/MYSQL_SETUP_GUIDE.md](docs/MYSQL_SETUP_GUIDE.md).

### Step 3 — Set your MySQL username and password

On the **first run**, `START_HERE.bat` creates `smartcare-db.properties` and opens it in Notepad.
Change these two lines and save (`Ctrl + S`):

```properties
db.user=root
db.password=YOUR_MYSQL_PASSWORD
```

Then close Notepad and press any key in the black window.

> Prefer not to use `root`? Create a dedicated account with
> [`database/create_app_user.sql`](database/create_app_user.sql) (edit the password inside first,
> run it in MySQL Workbench), then use `db.user=smartcare_app` and that password.
>
> `smartcare-db.properties` is private and is **never** included in the repository.

### Step 4 — Run

Double-click **`START_HERE.bat`**.

It will:
1. use the bundled Java 17 (nothing to install);
2. try to start the `MySQL80` service;
3. verify the JAR and `target\lib` driver;
4. launch the login window.

### Step 5 — Sign in

| Username | Initial password | Role |
|---|---|---|
| `admin` | `admin123` | ADMIN |
| `patient` | `patient123` | PATIENT (shared kiosk) |

**You must choose a new password at first login** (at least 8 characters, letters and digits,
not containing the username). This is enforced by the application.

Optional: double-click **`LOAD_DEMO_DATA.bat`** to load 500 fictional patients and ~600 appointments.
(It uses the `mysql` command-line client; if that is not installed, run
[`database/seed_demo_500.sql`](database/seed_demo_500.sql) in MySQL Workbench instead.)

---

## macOS and Linux (including MacBook Air)

The Windows launchers and the bundled Windows JRE **do not run on macOS/Linux**. The application
itself is cross-platform Java, so use the prebuilt JAR with a **JDK 17 or newer** installed on the Mac.

### macOS quick start

1. Install **JDK 17** and **MySQL Server 8** with Homebrew:
   ```bash
   brew install --cask temurin@17
   brew install mysql
   brew services start mysql
   ```
   (Or install the JDK from [Adoptium](https://adoptium.net/temurin/releases/?version=17).)
2. Download the ZIP, extract it, and open **Terminal** in the extracted folder.
3. Make the launcher executable once (the ZIP normally keeps this, but just in case):
   ```bash
   chmod +x START_HERE_MAC.command
   ```
4. Double-click **`START_HERE_MAC.command`** (or run `./START_HERE_MAC.command` from Terminal).
   On the first run it creates `smartcare-db.properties` in **TextEdit**:
   set `db.user` / `db.password` to your MySQL account, save with `Cmd+S`, then press Enter in Terminal.
5. Sign in with `admin` / `admin123` and change the password.

> Apple Silicon (M1/M2/M3/M4) is supported — Java bytecode is architecture-independent, and FlatLaf
> and the MySQL driver are pure Java.
>
> If macOS blocks the script, right-click it → **Open**, or run `xattr -d com.apple.quarantine START_HERE_MAC.command`.

### Linux quick start

Install a JDK 17 and MySQL 8 (`sudo apt install openjdk-17-jdk mysql-server` on Debian/Ubuntu),
create `smartcare-db.properties` from the example, then:

```bash
cd smartcare-main
java -jar target/smartcare-rhu-1.0-SNAPSHOT.jar
```

The JAR loads its schema from inside the package and creates the database/tables when the MySQL
account is allowed to. Everything else (login, demo data, troubleshooting) is the same as Windows.

---

## Troubleshooting

| Symptom | Fix |
|---|---|
| **“Windows protected your PC” / SmartScreen** | Click **More info → Run anyway**. For the `.bat`, right-click → **Properties** → **Unblock**. |
| **“vendor\jre17\bin\java.exe not found”** | The ZIP was not fully extracted. Extract all files again, keeping the folder structure. |
| **“MySQL80 service NOT FOUND”** | Install **MySQL Server 8.0**, not just Workbench. Then start the `MySQL80` service. |
| **“Cannot connect / Access denied”** | Open `smartcare-db.properties` and make sure `db.user` / `db.password` match your MySQL account. |
| **“Public Key Retrieval is not allowed”** | Add `&allowPublicKeyRetrieval=true` to the end of `db.params` in `smartcare-db.properties`. |
| **App says a table is missing** | Use a MySQL account that can create the database/tables, or run [`database/smartcare_db.sql`](database/smartcare_db.sql) in Workbench as an administrator. |
| **Window closes instantly** | Run `START_HERE.bat` from a normal folder (not inside the ZIP) and read `smartcare-log.txt`. |

The application shows a clear dialog with **Retry** / **Exit** for every database problem, so a
wrong password or a stopped MySQL service can be fixed and retried without restarting.

---

## What is in this repository

```
START_HERE.bat                 <-- double-click this to run (Windows)
START_HERE_MAC.command         <-- double-click this to run (macOS)
RUN_SMARTCARE.bat              alternative launcher (Windows)
LOAD_DEMO_DATA.bat             optional: load 500 demo patients
SETUP_AND_RUN.ps1              PowerShell launcher (same checks)
smartcare-db.properties.example  copy/template for the DB settings
vendor/jre17/                  bundled Java 17 runtime (Windows)
target/smartcare-rhu-1.0-SNAPSHOT.jar   compiled application
target/lib/                    runtime libraries (MySQL driver, FlatLaf)
database/                      schema, demo seed and optional app-user script
docs/                          setup guide, schema, reports and screenshots
src/                           Java source code (for developers)
pom.xml                        Maven build
```

## Build from source (developers)

Requires JDK 17+ and Maven. MySQL 8.0 is still needed at run time.

```bash
mvn clean package                                  # compile, test, build jar + target/lib
java -jar target/smartcare-rhu-1.0-SNAPSHOT.jar    # keep target/lib next to the jar
```

Run the unit tests with `mvn test`. The MySQL integration tests also run when
`SMARTCARE_TEST_DB_USER` / `SMARTCARE_TEST_DB_PASSWORD` are set.

The project can also be opened directly in **Apache NetBeans** (File → Open Project → Build with Dependencies → Run), but this is **not** needed to run the downloaded bundle.

---

## How it works

```
 ui ──► service ──► repository interfaces ──► repository.impl (JDBC) ──► MySQL smartcare_db
           │
           └──► structures (DoublyPatientList, priority heap, VisitNode linked lists, hash tables)
```

* **MySQL is the system of record.** On start-up the records are loaded into the same data structures
  used by V1.0, so the queue algorithm and DSA behaviour are preserved.
* **Every change is one SQL transaction**, together with its audit-log row and admin notification.
  Failures roll back both the database and the in-memory change.
* **The database enforces integrity**: foreign keys, `CHECK` constraints, ENUMs and a unique index that
  blocks double-booking the same doctor, date and time.
* Credentials come from `smartcare-db.properties`, environment variables or `-D` properties — never
  from source code.

Feature highlights: booking (patient/staff), appointment call/complete/cancel/reschedule/undo,
patient search and records, visit history, reports (“Today’s Pulse”), notifications, user settings,
audit log and the patient status tracker (patient ID + registered phone).

## Documentation

| Document | Contents |
|---|---|
| [docs/MYSQL_SETUP_GUIDE.md](docs/MYSQL_SETUP_GUIDE.md) | Install/start MySQL, create the database, credentials, run, backups, troubleshooting |
| [docs/DATABASE_SCHEMA.md](docs/DATABASE_SCHEMA.md) | Tables, keys, constraints, indexes and relationships |
| [docs/DATABASE_MIGRATION_GUIDE.md](docs/DATABASE_MIGRATION_GUIDE.md) | Importing an old `smartcare-data.bin` into MySQL |
| [docs/IMPLEMENTATION_REPORT.md](docs/IMPLEMENTATION_REPORT.md) | What was changed, why, and the test results |
| [docs/SYSTEM_AUDIT_REPORT.md](docs/SYSTEM_AUDIT_REPORT.md) | Audit of the project before the MySQL work |

## Security notes

- Keep `smartcare-db.properties`, database backups and `smartcare-data.bin*` private.
- Prefer a dedicated MySQL account with only `SELECT, INSERT, UPDATE, DELETE` on `smartcare_db`
  ([`database/create_app_user.sql`](database/create_app_user.sql)).
- Passwords are stored as PBKDF2-HMAC-SHA256 hashes (random salt, 600,000 iterations); 5 wrong
  attempts lock an account for 15 minutes.
- This is an educational system. Do not store real patient records without a privacy/security review,
  encrypted backups and clinical oversight.
