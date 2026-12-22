package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * How many late hours a running rental has already been charged for. The hourly job charges
 * each hour once and writes the count here, so a restart or a second run in the same hour
 * never takes the same hour twice.
 *
 * Added at start-up like the other columns, because the deployment has no separate migration
 * step. A failure leaves {@link #ready} false and the late charge then falls back to what the
 * return settles, rather than failing the whole site.
 */
@Component
public class LateChargeSchema {

    private static final Logger log = LoggerFactory.getLogger(LateChargeSchema.class);

    /** True once the late-hour column is known to exist. */
    public static volatile boolean ready = false;

    private final JdbcTemplate jdbc;

    public LateChargeSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private void addColumn(String table, String column, String definition) {
        try {
            Integer present = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() "
                            + "AND TABLE_NAME=? AND COLUMN_NAME=?", Integer.class, table, column);
            if (present != null && present > 0) return;
            jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            log.info("Added column {}.{}", table, column);
        } catch (Exception e) {
            log.warn("Could not add column {}.{}: {}", table, column, e.getMessage());
        }
    }

    @PostConstruct
    void ensureLateHourColumn() {
        try {
            Integer present = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() "
                            + "AND TABLE_NAME='rentals' AND COLUMN_NAME='late_hours_charged'", Integer.class);
            if (present == null || present == 0) {
                jdbc.execute("ALTER TABLE rentals ADD COLUMN late_hours_charged INT NOT NULL DEFAULT 0");
                log.info("Added column rentals.late_hours_charged");
            }
            addColumn("wallet_settings", "late_grace_minutes", "INT NOT NULL DEFAULT 0");
            ready = true;
        } catch (Throwable error) {
            ready = false;
            log.warn("The late-hour column could not be prepared; late fees stay at the return: {}",
                    error.getMessage());
        }
    }
}
