package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The money a rejection takes gets its own columns, so the amount and the reason a person
 * typed are on the return itself instead of buried in the review note, and the customer can
 * be shown both.
 *
 * The deployment has no separate migration step, so the columns are added at start-up the
 * same way the crack and photo columns are. Every step is best effort: a failure leaves
 * {@link #ready} false and the rest of the app then keeps the amount in the review row only,
 * rather than failing the rejection.
 */
@Component
public class ReturnMoneySchema {

    private static final Logger log = LoggerFactory.getLogger(ReturnMoneySchema.class);

    /** True once every rejection-money column is known to exist. */
    public static volatile boolean ready = false;

    private final JdbcTemplate jdbc;

    public ReturnMoneySchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureRejectionMoneyColumns() {
        try {
            boolean ok = true;
            ok &= addColumn("returns", "rejection_amount", "DECIMAL(10,2) NULL");
            ok &= addColumn("returns", "rejection_reason", "TEXT NULL");
            ok &= addColumn("manual_reviews", "amount", "DECIMAL(10,2) NULL");
            ready = ok;
            if (!ok) log.warn("Rejection money columns are incomplete; a rejection keeps its amount in the review row only.");
        } catch (Throwable error) {
            ready = false;
            log.warn("Rejection money columns could not be prepared; the site runs without them: {}",
                    error.getMessage());
        }
    }

    private boolean addColumn(String table, String column, String definition) {
        try {
            Integer present = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() "
                            + "AND TABLE_NAME=? AND COLUMN_NAME=?", Integer.class, table, column);
            if (present != null && present > 0) return true;
            jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            log.info("Added column {}.{}", table, column);
            return true;
        } catch (Exception e) {
            log.warn("Could not add column {}.{}: {}", table, column, e.getMessage());
            return false;
        }
    }
}
