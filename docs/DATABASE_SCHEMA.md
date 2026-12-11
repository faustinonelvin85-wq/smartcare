# Database Schema: `smartcare_db` (MySQL 8.0)

Source of truth: `database/smartcare_db.sql` (InnoDB, `utf8mb4`, `utf8mb4_0900_ai_ci`). The same file is packaged in the jar as `db/smartcare_db.sql`, so the application can create missing tables.

## Relationships

```mermaid
erDiagram
    patients ||--o{ appointments : "books"
    doctors ||--o{ appointments : "sees"
    patients ||--o{ visit_history : "has"
    appointments |o--o{ visit_history : "produced"
    users |o--o{ visit_history : "recorded_by"
    patients |o--o{ users : "linked account"
    appointments |o--o{ notifications : "about"
    users |o--o{ audit_logs : "performed"
```

| Child → Parent | Column | On delete | Why |
|---|---|---|---|
| appointments → patients | `patient_id` | RESTRICT | A patient with bookings cannot vanish; the service deletes cancelled bookings first |
| appointments → doctors | `doctor_id` | RESTRICT | Doctors with bookings cannot be removed |
| visit_history → patients | `patient_id` | CASCADE | Visits belong to the patient (patients with visits cannot be deleted by the app anyway) |
| visit_history → appointments | `appointment_id` | SET NULL | Keep the visit if the booking row is removed (e.g. undo) |
| visit_history → users | `recorded_by` | SET NULL | Keep the visit if the account is removed |
| users → patients | `patient_id` | SET NULL | Optional link from a PATIENT account to a record |
| notifications → appointments | `related_appointment_id` | SET NULL | Keep the notification text |
| audit_logs → users | `user_id` | SET NULL | Keep the audit trail; username is also copied |

All `ON UPDATE` actions are RESTRICT: IDs never change.

## Tables

### `patients`
| Column | Type | Null | Notes |
|---|---|---|---|
| `patient_id` | VARCHAR(20) | PK | Application format `P-1001` (preserved from V1.0) |
| `full_name` | VARCHAR(80) | NOT NULL | indexed |
| `phone` | VARCHAR(20) | NOT NULL | indexed (tracker, search) |
| `email` | VARCHAR(120) | NULL | |
| `location` | VARCHAR(255) | NULL | |
| `age` | TINYINT UNSIGNED | NOT NULL | `CHECK (age <= 120)` |
| `sex` | VARCHAR(20) | NOT NULL | |
| `symptoms` | VARCHAR(1000) | NOT NULL | |
| `priority_category` | ENUM('Routine','Senior citizen','PWD','Pregnant','Urgent','Emergency') | NOT NULL | |
| `priority_score` | SMALLINT | NOT NULL | `CHECK (0..100)` |
| `arrival_at` | DATETIME(6) | NOT NULL | FIFO tie-break of the queue (microseconds kept) |
| `created_at`, `updated_at` | DATETIME | NOT NULL | automatic |

Indexes: `idx_patients_full_name`, `idx_patients_phone`, `idx_patients_priority (priority_score, arrival_at)`.

### `appointments`
| Column | Type | Null | Notes |
|---|---|---|---|
| `appointment_id` | VARCHAR(20) | PK | `SC-2001` (preserved) |
| `sort_order` | BIGINT UNSIGNED AUTO_INCREMENT | NOT NULL, UNIQUE | keeps booking order (the in-memory `LinkedHashMap` order) |
| `patient_id` | VARCHAR(20) | NOT NULL | FK → patients |
| `doctor_id` | INT UNSIGNED | NOT NULL | FK → doctors |
| `appointment_date` | DATE | NOT NULL | indexed |
| `appointment_time` | TIME | NOT NULL | shown as `09:00 AM` |
| `consultation_type` | VARCHAR(100) | NOT NULL | |
| `status` | ENUM('Scheduled','Rescheduled','In Progress','Completed','Cancelled') | NOT NULL | indexed |
| `active_slot` | VARCHAR(64) GENERATED (STORED) | NULL | `doctor|date|time` only while Scheduled/Rescheduled; **UNIQUE** → no double booking |
| `created_at`, `updated_at` | DATETIME | NOT NULL | |

Indexes: `uq_appointments_active_slot`, `idx_appointments_patient`, `idx_appointments_date`, `idx_appointments_status`, `idx_appointments_doctor_date`.

### `doctors`
`doctor_id` INT UNSIGNED PK AI · `full_name` VARCHAR(100) UNIQUE · `is_active` TINYINT(1) · `created_at`. Seeded with Dr. Santos, Dr. Reyes, Dr. Cruz (`ClinicCatalog`). The application maps doctor names to IDs.

### `visit_history`
`visit_id` BIGINT PK AI · `patient_id` FK · `appointment_id` FK NULL · `visit_datetime` DATETIME(6) · `diagnosis` VARCHAR(500) · `treatment` VARCHAR(500) · `recorded_by` FK users NULL · `created_at`. Index `(patient_id, visit_datetime)`. Loaded oldest-first into each patient's `VisitNode` linked list (newest at the head, as in V1.0).

### `users`
| Column | Type | Notes |
|---|---|---|
| `user_id` | INT UNSIGNED PK AI | |
| `username` | VARCHAR(50) UNIQUE | case-insensitive (collation) |
| `full_name` | VARCHAR(100) | |
| `role` | ENUM('ADMIN','PATIENT') | indexed |
| `password_hash` | VARCHAR(255) | Base64 PBKDF2-HMAC-SHA256 (256-bit) |
| `password_salt` | VARCHAR(64) | Base64 random 16-byte salt, unique per account |
| `hash_iterations` | INT UNSIGNED | 600,000 for new hashes |
| `hash_algorithm` | VARCHAR(40) | `PBKDF2WithHmacSHA256` |
| `must_change_password` | TINYINT(1) | 1 for initial / reset passwords |
| `is_active` | TINYINT(1) | disabled accounts cannot sign in |
| `failed_login_attempts`, `locked_until` | INT, DATETIME NULL | lockout |
| `last_login_at` | DATETIME NULL | |
| `patient_id` | VARCHAR(20) NULL | FK → patients |
| `created_at`, `updated_at` | DATETIME | |

### `notifications`
`notification_id` BIGINT PK AI (starts at 1001; shown as `NOTIF-1001`) · `notification_type` VARCHAR(50) · `message` VARCHAR(500) · `recipient_role` ENUM('ADMIN','PATIENT') · `related_appointment_id` FK NULL · `is_read`, `is_archived` TINYINT(1) · `created_at` DATETIME(6) · `read_at`, `archived_at`. Indexes `(recipient_role, is_archived, created_at)` and `(recipient_role, is_archived, is_read)`.

### `audit_logs`
`audit_id` BIGINT PK AI · `user_id` FK NULL · `username` VARCHAR(50) · `user_role` VARCHAR(20) · `action` VARCHAR(50) · `entity_type` VARCHAR(30) · `entity_id` VARCHAR(40) · `details` VARCHAR(1000) (old → new values) · `created_at` DATETIME(6). Indexes on `created_at`, `(entity_type, entity_id)`, `user_id`, `action`.

Actions recorded: `BOOK_APPOINTMENT`, `RESCHEDULE_APPOINTMENT`, `UPDATE_STATUS`, `CANCEL_APPOINTMENT`, `UPDATE_PRIORITY`, `CALL_NEXT_PATIENT`, `UPDATE_PATIENT`, `DELETE_PATIENT`, `UNDO`, `LOGIN`, `LOGIN_FAILED`, `LOGIN_BLOCKED`, `ACCOUNT_LOCKED`, `LOGOUT`, `PASSWORD_CHANGE`, `PASSWORD_REHASH`, `CREATE_USER`, `UPDATE_USER`, `RESET_PASSWORD`, `UNLOCK_USER`, `LEGACY_MIGRATION`.

### `system_settings`
Key/value (`setting_key` VARCHAR(64) PK, `setting_value` VARCHAR(255), `description`, `updated_at`).

| Key | Default | Used for |
|---|---|---|
| `schema_version` | 1 | start-up compatibility check |
| `next_patient_number` | 1001 | next `P-####` (formerly stored in the `.bin` file) |
| `next_booking_number` | 2001 | next `SC-####` |
| `max_failed_logins` | 5 | lockout threshold |
| `lockout_minutes` | 15 | lockout duration |
| `clinic_name` | Smart Care RHU | reports |

### `migration_history`
`migration_id` PK · `source_file` · `source_sha256` CHAR(64) **UNIQUE** (a file is imported only once) · `backup_file` · counts of patients / appointments / visits · `migrated_at` · `log_text`.

### View `v_appointment_details`
Appointments joined with patient name/phone/priority and doctor name, time formatted as `hh:mm AM`. For checking data in Workbench.

## Normalization notes

- Doctors are a separate table referenced by ID (no repeated names in appointments).
- Patient data lives once in `patients`; appointments reference it. (In the V1.0 file every appointment carried a full copy of its patient object.)
- Visit history is its own table instead of a nested list.
- Counters, lockout policy and schema version are rows in `system_settings`, not code constants or file fields.
- `active_slot` is a generated column derived from other columns; it adds no redundant data that could drift.

## How the application writes

Each user action produces a **change set** with only the rows that differ before/after the action and writes it in one transaction in this order: insert patients → update patients → delete appointments → update appointments → insert appointments → visit changes → delete patients → counters → audit rows → notifications. Any failure rolls back everything (and the in-memory records). See `JdbcClinicRepository.write`.
