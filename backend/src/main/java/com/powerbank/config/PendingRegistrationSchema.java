package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Creates the pending_registrations table when it is missing, in the same defensive style as the
 * admin_account_requests patch. The project runs with ddl-auto: none, so schema changes that ship
 * with a release are applied here instead of by hand on every environment.
 */
@Component
public class PendingRegistrationSchema {

    private final JdbcTemplate jdbc;

    public PendingRegistrationSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureTable() {
        try {
            jdbc.queryForList("SELECT id FROM pending_registrations LIMIT 1");
        } catch (Exception missing) {
            try {
                jdbc.execute("""
                        CREATE TABLE IF NOT EXISTS pending_registrations (
                            id            BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
                            full_name     VARCHAR(120) NOT NULL,
                            email         VARCHAR(190) NOT NULL,
                            phone         VARCHAR(20)  NULL,
                            password_hash VARCHAR(255) NOT NULL,
                            code_hash     CHAR(64)     NOT NULL,
                            attempts      INT UNSIGNED NOT NULL DEFAULT 0,
                            expires_at    TIMESTAMP    NOT NULL,
                            created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                            CONSTRAINT uq_pending_registrations_email UNIQUE (email),
                            INDEX idx_pending_registrations_expires (expires_at)
                        ) ENGINE=InnoDB
                        """);
            } catch (Exception alsoFailed) {
                /* the table may already exist, or the database user may lack DDL rights */
            }
        }
    }
}
