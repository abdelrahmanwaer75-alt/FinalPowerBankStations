package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Requests to change a staff member's own name or email, and the code that proves
 * a new address belongs to them.
 */
@Component
public class ProfileChangeSchema {

    private static final Logger log = LoggerFactory.getLogger(ProfileChangeSchema.class);

    private final JdbcTemplate jdbc;

    public ProfileChangeSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureTable() {
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS profile_change_requests ("
                    + "id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY, "
                    + "user_id BIGINT UNSIGNED NOT NULL, "
                    + "kind VARCHAR(10) NOT NULL, "
                    + "new_value VARCHAR(190) NOT NULL, "
                    + "code_hash VARCHAR(64) NULL, "
                    + "code_expires_at TIMESTAMP NULL, "
                    + "code_attempts INT NOT NULL DEFAULT 0, "
                    + "status VARCHAR(20) NOT NULL DEFAULT 'AWAITING_CODE', "
                    + "requested_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, "
                    + "decided_by BIGINT UNSIGNED NULL, "
                    + "decided_at TIMESTAMP NULL, "
                    + "note VARCHAR(300) NULL, "
                    + "INDEX idx_profile_change_user (user_id), "
                    + "INDEX idx_profile_change_status (status)"
                    + ") ENGINE=InnoDB");
        } catch (Exception e) {
            log.warn("Could not create profile_change_requests: {}", e.getMessage());
        }
    }
}
