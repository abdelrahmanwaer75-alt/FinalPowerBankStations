USE powerbank_stations;

ALTER TABLE users
    ADD COLUMN auth_version INT UNSIGNED NOT NULL DEFAULT 0 AFTER last_login_at;

CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at);
