-- =====================================================================
-- Smart Care V1.0 - RHU Appointment Reservation and Patient Queue
-- MySQL 8.0 initialization script
--
-- Run in MySQL Workbench 8.0 CE:  File > Open SQL Script... > this file,
-- then Query > Execute (All or Selection)   [lightning-bolt icon, Ctrl+Shift+Enter]
--
-- Safe to run more than once: every table uses CREATE TABLE IF NOT EXISTS
-- and every seed row uses INSERT IGNORE, so existing data is never
-- dropped or overwritten.
--
-- The application also reads this same file (packaged inside the jar) to
-- create any missing tables on start-up. When the application runs it,
-- the CREATE DATABASE and USE statements are skipped and the database
-- named in smartcare-db.properties is used instead.
-- =====================================================================

CREATE DATABASE IF NOT EXISTS smartcare_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE smartcare_db;

-- ---------------------------------------------------------------------
-- system_settings: key/value configuration and the ID counters that
-- used to live in smartcare-data.bin (next P-#### and SC-#### numbers).
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS system_settings (
    setting_key    VARCHAR(64)  NOT NULL,
    setting_value  VARCHAR(255) NOT NULL,
    description    VARCHAR(255) NULL,
    updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (setting_key)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------
-- doctors: reference data (formerly free text in every appointment).
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS doctors (
    doctor_id   INT UNSIGNED NOT NULL AUTO_INCREMENT,
    full_name   VARCHAR(100) NOT NULL,
    is_active   TINYINT(1)   NOT NULL DEFAULT 1,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (doctor_id),
    UNIQUE KEY uq_doctors_full_name (full_name)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------
-- patients: one row per registered patient. patient_id keeps the
-- application format (P-1001) so existing IDs are preserved.
-- arrival_at drives FIFO ordering among equal priority scores.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS patients (
    patient_id         VARCHAR(20)  NOT NULL,
    full_name          VARCHAR(80)  NOT NULL,
    phone              VARCHAR(20)  NOT NULL,
    email              VARCHAR(120) NULL,
    location           VARCHAR(255) NULL,
    age                TINYINT UNSIGNED NOT NULL,
    sex                VARCHAR(20)  NOT NULL,
    symptoms           VARCHAR(1000) NOT NULL,
    priority_category  ENUM('Routine','Senior citizen','PWD','Pregnant','Urgent','Emergency') NOT NULL,
    priority_score     SMALLINT     NOT NULL,
    arrival_at         DATETIME(6)  NOT NULL,
    created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (patient_id),
    KEY idx_patients_full_name (full_name),
    KEY idx_patients_phone (phone),
    KEY idx_patients_priority (priority_score, arrival_at),
    CONSTRAINT chk_patients_age CHECK (age <= 120),
    CONSTRAINT chk_patients_score CHECK (priority_score BETWEEN 0 AND 100)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------
-- users: login accounts. Passwords are PBKDF2-HMAC-SHA256 hashes with a
-- per-user random salt (Base64). Plain-text passwords are never stored.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    user_id               INT UNSIGNED NOT NULL AUTO_INCREMENT,
    username              VARCHAR(50)  NOT NULL,
    full_name             VARCHAR(100) NOT NULL,
    role                  ENUM('ADMIN','PATIENT') NOT NULL,
    password_hash         VARCHAR(255) NOT NULL,
    password_salt         VARCHAR(64)  NOT NULL,
    hash_iterations       INT UNSIGNED NOT NULL,
    hash_algorithm        VARCHAR(40)  NOT NULL DEFAULT 'PBKDF2WithHmacSHA256',
    must_change_password  TINYINT(1)   NOT NULL DEFAULT 1,
    is_active             TINYINT(1)   NOT NULL DEFAULT 1,
    failed_login_attempts INT UNSIGNED NOT NULL DEFAULT 0,
    locked_until          DATETIME     NULL,
    last_login_at         DATETIME     NULL,
    patient_id            VARCHAR(20)  NULL,
    created_at            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id),
    UNIQUE KEY uq_users_username (username),
    KEY idx_users_role (role),
    CONSTRAINT fk_users_patient FOREIGN KEY (patient_id)
        REFERENCES patients (patient_id) ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------
-- appointments: one row per booking (SC-2001 ...).
-- sort_order preserves booking order (the in-memory LinkedHashMap order).
-- active_slot is filled only while the appointment is Scheduled or
-- Rescheduled, and its UNIQUE index makes it impossible to store two
-- active bookings for the same doctor, date and time (NULLs are allowed
-- to repeat, so completed/cancelled history is unaffected).
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS appointments (
    appointment_id     VARCHAR(20)  NOT NULL,
    sort_order         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    patient_id         VARCHAR(20)  NOT NULL,
    doctor_id          INT UNSIGNED NOT NULL,
    appointment_date   DATE         NOT NULL,
    appointment_time   TIME         NOT NULL,
    consultation_type  VARCHAR(100) NOT NULL,
    status             ENUM('Scheduled','Rescheduled','In Progress','Completed','Cancelled') NOT NULL DEFAULT 'Scheduled',
    active_slot        VARCHAR(64) GENERATED ALWAYS AS (
                           CASE WHEN status IN ('Scheduled','Rescheduled')
                                THEN CONCAT(doctor_id, '|', appointment_date, '|', appointment_time)
                                ELSE NULL END) STORED,
    created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (appointment_id),
    UNIQUE KEY uq_appointments_sort_order (sort_order),
    UNIQUE KEY uq_appointments_active_slot (active_slot),
    KEY idx_appointments_patient (patient_id),
    KEY idx_appointments_date (appointment_date),
    KEY idx_appointments_status (status),
    KEY idx_appointments_doctor_date (doctor_id, appointment_date),
    CONSTRAINT fk_appointments_patient FOREIGN KEY (patient_id)
        REFERENCES patients (patient_id) ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_appointments_doctor FOREIGN KEY (doctor_id)
        REFERENCES doctors (doctor_id) ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------
-- visit_history: rows of the per-patient VisitNode linked list.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS visit_history (
    visit_id        BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    patient_id      VARCHAR(20)  NOT NULL,
    appointment_id  VARCHAR(20)  NULL,
    visit_datetime  DATETIME(6)  NOT NULL,
    diagnosis       VARCHAR(500) NOT NULL,
    treatment       VARCHAR(500) NOT NULL,
    recorded_by     INT UNSIGNED NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (visit_id),
    KEY idx_visit_history_patient (patient_id, visit_datetime),
    KEY idx_visit_history_appointment (appointment_id),
    CONSTRAINT fk_visit_history_patient FOREIGN KEY (patient_id)
        REFERENCES patients (patient_id) ON UPDATE RESTRICT ON DELETE CASCADE,
    CONSTRAINT fk_visit_history_appointment FOREIGN KEY (appointment_id)
        REFERENCES appointments (appointment_id) ON UPDATE RESTRICT ON DELETE SET NULL,
    CONSTRAINT fk_visit_history_user FOREIGN KEY (recorded_by)
        REFERENCES users (user_id) ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------
-- notifications: admin notification centre (shown as NOTIF-1001 ...).
-- "Clear all" archives rows instead of deleting them.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS notifications (
    notification_id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    notification_type       VARCHAR(50)  NOT NULL,
    message                 VARCHAR(500) NOT NULL,
    recipient_role          ENUM('ADMIN','PATIENT') NOT NULL DEFAULT 'ADMIN',
    related_appointment_id  VARCHAR(20)  NULL,
    is_read                 TINYINT(1)   NOT NULL DEFAULT 0,
    is_archived             TINYINT(1)   NOT NULL DEFAULT 0,
    created_at              DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    read_at                 DATETIME     NULL,
    archived_at             DATETIME     NULL,
    PRIMARY KEY (notification_id),
    KEY idx_notifications_inbox (recipient_role, is_archived, created_at),
    KEY idx_notifications_unread (recipient_role, is_archived, is_read),
    CONSTRAINT fk_notifications_appointment FOREIGN KEY (related_appointment_id)
        REFERENCES appointments (appointment_id) ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE = InnoDB AUTO_INCREMENT = 1001;

-- ---------------------------------------------------------------------
-- audit_logs: who did what, when, to which record.
-- username/user_role are copied so the entry stays readable even if the
-- account is later removed.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS audit_logs (
    audit_id     BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id      INT UNSIGNED  NULL,
    username     VARCHAR(50)   NULL,
    user_role    VARCHAR(20)   NOT NULL,
    action       VARCHAR(50)   NOT NULL,
    entity_type  VARCHAR(30)   NULL,
    entity_id    VARCHAR(40)   NULL,
    details      VARCHAR(1000) NULL,
    created_at   DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (audit_id),
    KEY idx_audit_logs_created (created_at),
    KEY idx_audit_logs_entity (entity_type, entity_id),
    KEY idx_audit_logs_user (user_id),
    KEY idx_audit_logs_action (action),
    CONSTRAINT fk_audit_logs_user FOREIGN KEY (user_id)
        REFERENCES users (user_id) ON UPDATE RESTRICT ON DELETE SET NULL
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------
-- migration_history: one row per legacy smartcare-data.bin imported.
-- The SHA-256 of the file is unique, so the same file is never imported
-- twice.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS migration_history (
    migration_id           INT UNSIGNED NOT NULL AUTO_INCREMENT,
    source_file            VARCHAR(500) NOT NULL,
    source_sha256          CHAR(64)     NOT NULL,
    backup_file            VARCHAR(500) NULL,
    patients_migrated      INT UNSIGNED NOT NULL,
    appointments_migrated  INT UNSIGNED NOT NULL,
    visits_migrated        INT UNSIGNED NOT NULL,
    migrated_at            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    log_text               TEXT         NULL,
    PRIMARY KEY (migration_id),
    UNIQUE KEY uq_migration_history_sha256 (source_sha256)
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------
-- Read-only view for checking records in MySQL Workbench.
-- ---------------------------------------------------------------------
CREATE OR REPLACE VIEW v_appointment_details AS
SELECT a.appointment_id,
       a.patient_id,
       p.full_name          AS patient_name,
       p.phone,
       d.full_name          AS doctor,
       a.appointment_date,
       DATE_FORMAT(a.appointment_time, '%h:%i %p') AS appointment_time,
       a.consultation_type,
       a.status,
       p.priority_category,
       p.priority_score,
       a.created_at,
       a.updated_at
FROM appointments a
JOIN patients p ON p.patient_id = a.patient_id
JOIN doctors  d ON d.doctor_id  = a.doctor_id;

-- =====================================================================
-- Seed data (INSERT IGNORE: existing rows are left untouched)
-- =====================================================================

INSERT IGNORE INTO system_settings (setting_key, setting_value, description) VALUES
    ('schema_version',      '1',              'Database schema version used by the application'),
    ('clinic_name',         'Smart Care RHU', 'Clinic name shown in reports'),
    ('next_patient_number', '1001',           'Next patient number (IDs look like P-1001)'),
    ('next_booking_number', '2001',           'Next booking number (IDs look like SC-2001)'),
    ('max_failed_logins',   '5',              'Failed sign-ins before an account is locked'),
    ('lockout_minutes',     '15',             'How long a locked account stays locked');

INSERT IGNORE INTO doctors (full_name) VALUES
    ('Dr. Santos'),
    ('Dr. Reyes'),
    ('Dr. Cruz');

-- Initial accounts. IMPORTANT - READ BEFORE FIRST USE:
--   admin   / admin123     (role ADMIN)
--   patient / patient123   (role PATIENT, shared patient kiosk account)
-- These are the same classroom passwords as Smart Care V1.0. Both rows have
-- must_change_password = 1: the application refuses to open the dashboard
-- until a new password (at least 8 characters, letters and digits) is set
-- at the first sign-in. Only hashes are stored (PBKDF2-HMAC-SHA256,
-- 120,000 iterations); the application re-hashes with 600,000 iterations
-- and a fresh random salt when the password is changed.
INSERT IGNORE INTO users
    (username, full_name, role, password_hash, password_salt, hash_iterations, must_change_password)
VALUES
    ('admin',   'System Administrator', 'ADMIN',
     'xch3c2mBVDfmMG1AK4WgKraNt1OUBzs8x0PzzC5hADI=', 'U21hcnRDYXJlRGVtb0FkbWluU2FsdA==', 120000, 1),
    ('patient', 'Patient Kiosk',        'PATIENT',
     'gv+jAe6AnUScNKIXI0VGDBqECD2BfwPivXWd9n3Y6eQ=', 'U21hcnRDYXJlRGVtb1BhdGllbnRTYWx0', 120000, 1);
