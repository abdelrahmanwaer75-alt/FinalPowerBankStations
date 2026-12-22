package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The points a customer already had turned into gift balance before points became something
 * they redeem by hand.
 *
 * When this column is added for the first time it is filled with each account's points total at
 * that moment: those points were already paid into the wallet by the old automatic conversion,
 * so they are never paid a second time. Only points earned after this snapshot stay redeemable.
 * Added at start-up like the other columns, because the deployment has no separate migration step.
 */
@Component
public class PointsRedemptionSchema {

    private static final Logger log = LoggerFactory.getLogger(PointsRedemptionSchema.class);

    /** True once the baseline column is known to exist. */
    public static volatile boolean ready = false;

    private final JdbcTemplate jdbc;

    public PointsRedemptionSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureBaselineColumn() {
        try {
            Integer present = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() "
                            + "AND TABLE_NAME='users' AND COLUMN_NAME='points_converted_baseline'",
                    Integer.class);
            if (present != null && present > 0) {
                ready = true;
                return;
            }
            jdbc.execute("ALTER TABLE users ADD COLUMN points_converted_baseline INT NOT NULL DEFAULT 0");
            int filled = jdbc.update("UPDATE users u SET u.points_converted_baseline = "
                    + "(SELECT COALESCE(SUM(p.points), 0) FROM point_entries p WHERE p.user_id = u.id)");
            log.info("Added users.points_converted_baseline and filled {} accounts", filled);
            ready = true;
        } catch (Throwable error) {
            ready = false;
            log.warn("The points baseline column could not be prepared; redeeming stays off: {}",
                    error.getMessage());
        }
    }
}
