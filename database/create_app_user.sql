-- =====================================================================
-- Smart Care V1.0 - dedicated, least-privilege MySQL account (OPTIONAL but recommended)
--
-- Run in MySQL Workbench while connected as root, AFTER smartcare_db.sql.
-- 1. Replace  CHANGE_ME_Strong#Password1  with your own password (both lines).
-- 2. Execute the whole script.
-- 3. Put the same username/password in smartcare-db.properties.
--
-- The account can read and change SmartCare data but cannot drop tables, create
-- other databases or touch any other schema. (The application needs CREATE/ALTER
-- only if tables are missing; run smartcare_db.sql as root instead.)
-- =====================================================================

CREATE USER IF NOT EXISTS 'smartcare_app'@'localhost' IDENTIFIED BY 'CHANGE_ME_Strong#Password1';
CREATE USER IF NOT EXISTS 'smartcare_app'@'127.0.0.1' IDENTIFIED BY 'CHANGE_ME_Strong#Password1';

GRANT SELECT, INSERT, UPDATE, DELETE ON smartcare_db.* TO 'smartcare_app'@'localhost';
GRANT SELECT, INSERT, UPDATE, DELETE ON smartcare_db.* TO 'smartcare_app'@'127.0.0.1';

FLUSH PRIVILEGES;

-- Check:
SHOW GRANTS FOR 'smartcare_app'@'localhost';
