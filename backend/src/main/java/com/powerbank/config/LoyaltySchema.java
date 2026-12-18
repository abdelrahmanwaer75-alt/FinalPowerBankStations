package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Points and referrals need a code per account, a link to whoever invited them, and a ledger
 * of what was earned. Applied at startup like the other small schema fixes, because the
 * deployment has no separate migration step.
 */
@Component
public class LoyaltySchema {

    private static final Logger log = LoggerFactory.getLogger(LoyaltySchema.class);

    private final JdbcTemplate jdbc;

    public LoyaltySchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureLoyaltySchema() {
        addColumn("referral_code", "VARCHAR(12) NULL");
        addColumn("referred_by_user_id", "BIGINT NULL");
        addColumn("referral_credited_at", "TIMESTAMP NULL");
        try {
            jdbc.execute("ALTER TABLE users ADD UNIQUE KEY uq_users_referral_code (referral_code)");
        } catch (Exception ignored) {
            /* already there */
        }
        try {
            jdbc.execute("ALTER TABLE pending_registrations ADD COLUMN referral_code VARCHAR(12) NULL");
        } catch (Exception ignored) {
            /* already there */
        }
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS point_entries ("
                    + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, "
                    + "user_id BIGINT NOT NULL, "
                    + "points INT NOT NULL, "
                    + "reason VARCHAR(40) NOT NULL, "
                    + "rental_id BIGINT NULL, "
                    + "created_at TIMESTAMP NOT NULL, "
                    + "INDEX idx_points_user (user_id), "
                    + "UNIQUE KEY uq_points_rental (rental_id, reason)"
                    + ") ENGINE=InnoDB");
        } catch (Exception e) {
            log.warn("Could not create point_entries: {}", e.getMessage());
        }
    }

    private void addColumn(String name, String definition) {
        try {
            jdbc.execute("ALTER TABLE users ADD COLUMN " + name + " " + definition);
        } catch (Exception ignored) {
            /* the column already exists */
        }
    }
}
