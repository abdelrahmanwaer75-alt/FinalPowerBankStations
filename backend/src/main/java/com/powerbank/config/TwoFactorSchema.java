package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Adds the two-factor columns on users and the auth_sessions table. The deployment has no separate
 * migration step, so the small schema fixes are applied here at startup, like the fee columns.
 */
@Component
public class TwoFactorSchema {

    private static final Logger log = LoggerFactory.getLogger(TwoFactorSchema.class);

    private final JdbcTemplate jdbc;

    public TwoFactorSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureTwoFactorSchema() {
        addColumn("totp_secret", "VARCHAR(64) NULL");
        addColumn("totp_enabled_at", "TIMESTAMP NULL");
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS user_recovery_codes ("
                    + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, "
                    + "user_id BIGINT NOT NULL, "
                    + "code_hash CHAR(64) NOT NULL, "
                    + "created_at TIMESTAMP NOT NULL, "
                    + "used_at TIMESTAMP NULL, "
                    + "INDEX idx_recovery_user (user_id)"
                    + ") ENGINE=InnoDB");
        } catch (Exception e) {
            log.warn("Could not create user_recovery_codes: {}", e.getMessage());
        }
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS auth_sessions ("
                    + "id VARCHAR(40) NOT NULL PRIMARY KEY, "
                    + "user_id BIGINT NOT NULL, "
                    + "created_at TIMESTAMP NOT NULL, "
                    + "last_seen_at TIMESTAMP NOT NULL, "
                    + "ip VARCHAR(60) NULL, "
                    + "user_agent VARCHAR(255) NULL, "
                    + "revoked_at TIMESTAMP NULL, "
                    + "INDEX idx_auth_sessions_user (user_id)"
                    + ") ENGINE=InnoDB");
        } catch (Exception e) {
            log.warn("Could not create auth_sessions: {}", e.getMessage());
        }
    }

    private void addColumn(String name, String definition) {
        try {
            Integer present = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() "
                            + "AND TABLE_NAME='users' AND COLUMN_NAME=?", Integer.class, name);
            if (present != null && present == 0) {
                jdbc.execute("ALTER TABLE users ADD COLUMN " + name + " " + definition);
                log.info("Added users.{}", name);
            }
        } catch (Exception e) {
            log.warn("Could not add users.{}: {}", name, e.getMessage());
        }
    }
}
