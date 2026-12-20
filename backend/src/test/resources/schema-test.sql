-- Only the tables the application creates with MySQL-only DDL, written the way an
-- in-memory database accepts them. Test scope only.
CREATE TABLE IF NOT EXISTS system_settings (
    setting_key VARCHAR(120) NOT NULL PRIMARY KEY,
    setting_value VARCHAR(500),
    updated_by BIGINT,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
