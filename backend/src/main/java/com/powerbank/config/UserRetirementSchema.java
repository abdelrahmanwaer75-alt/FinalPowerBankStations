package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Deleting a customer account retires it rather than erasing it: the row stays so the
 * rentals, wallet and points it owns keep an owner, and signing up again with the same
 * address brings the same person back to the same history.
 */
@Component
public class UserRetirementSchema {

    private static final Logger log = LoggerFactory.getLogger(UserRetirementSchema.class);

    private final JdbcTemplate jdbc;

    public UserRetirementSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureColumn() {
        try {
            Integer exists = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND TABLE_NAME = 'users' AND COLUMN_NAME = 'deleted_at'", Integer.class);
            if (exists == null || exists == 0) {
                jdbc.execute("ALTER TABLE users ADD COLUMN deleted_at TIMESTAMP NULL");
                log.info("Added users.deleted_at");
            }
        } catch (Exception e) {
            log.warn("Could not add users.deleted_at: {}", e.getMessage());
        }
    }
}
