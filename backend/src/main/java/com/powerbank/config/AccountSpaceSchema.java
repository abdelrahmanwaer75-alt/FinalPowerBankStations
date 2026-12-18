package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Customers and staff live in separate worlds.
 *
 * The same email may belong to a customer account and to a staff account, because
 * they are two different people as far as the site is concerned: a customer address
 * no longer blocks an admin account, and the other way round. Every row says which
 * world it belongs to, and the email is unique inside a world rather than across the
 * whole table.
 */
@Component
public class AccountSpaceSchema {

    private static final Logger log = LoggerFactory.getLogger(AccountSpaceSchema.class);

    private final JdbcTemplate jdbc;

    public AccountSpaceSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureSpace() {
        try {
            Integer hasColumn = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND TABLE_NAME = 'users' AND COLUMN_NAME = 'space'", Integer.class);
            if (hasColumn == null || hasColumn == 0) {
                jdbc.execute("ALTER TABLE users ADD COLUMN space VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER'");
                log.info("Added users.space");
            }
            // Anyone who already holds a staff role belongs to the staff world.
            jdbc.update("UPDATE users SET space = 'STAFF' WHERE id IN ("
                    + "SELECT DISTINCT ur.user_id FROM user_roles ur JOIN roles r ON r.id = ur.role_id "
                    + "WHERE r.name IN ('SUPER_ADMIN','ADMIN','STATION_MANAGER'))");
        } catch (Exception e) {
            log.warn("Could not add users.space: {}", e.getMessage());
        }
        dropEmailOnlyUnique();
        addEmailSpaceUnique();
    }

    /** The old rule allowed one row per email in the whole table; it has to go. */
    private void dropEmailOnlyUnique() {
        try {
            List<String> indexes = jdbc.queryForList(
                    "SELECT INDEX_NAME FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND TABLE_NAME = 'users' AND NON_UNIQUE = 0 AND COLUMN_NAME = 'email' "
                            + "GROUP BY INDEX_NAME HAVING COUNT(*) = 1", String.class);
            for (String index : indexes) {
                if ("PRIMARY".equalsIgnoreCase(index)) continue;
                jdbc.execute("ALTER TABLE users DROP INDEX " + index);
                log.info("Dropped unique index {} on users.email", index);
            }
        } catch (Exception e) {
            log.warn("Could not drop the email-only unique index: {}", e.getMessage());
        }
    }

    /** One email per world, and the same email allowed once in each world. */
    private void addEmailSpaceUnique() {
        try {
            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND TABLE_NAME = 'users' AND INDEX_NAME = 'uq_users_email_space'", Integer.class);
            if (count == null || count == 0) {
                jdbc.execute("ALTER TABLE users ADD UNIQUE KEY uq_users_email_space (email, space)");
                log.info("Added uq_users_email_space");
            }
        } catch (Exception e) {
            log.warn("Could not add uq_users_email_space: {}", e.getMessage());
        }
    }
}
