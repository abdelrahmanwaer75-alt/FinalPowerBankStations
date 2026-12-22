package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The fee a customer pays for giving up a hold or never collecting it. Two settings rows carry
 * the amount and the grace period, and the reservation keeps what it was charged so the same
 * hold can never be charged twice and the customer can see it on the reservation.
 *
 * Added at start-up like the other columns, because the deployment has no separate migration
 * step. A failure leaves {@link #ready} false and no fee is taken, which is the safe side.
 */
@Component
public class CancellationFeeSchema {

    private static final Logger log = LoggerFactory.getLogger(CancellationFeeSchema.class);

    /** True once every column below exists. */
    public static volatile boolean ready = false;

    private final JdbcTemplate jdbc;

    public CancellationFeeSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureCancellationFeeColumns() {
        try {
            boolean ok = true;
            ok &= addColumn("wallet_settings", "cancel_fee", "DECIMAL(10,2) NOT NULL DEFAULT 0.00");
            ok &= addColumn("wallet_settings", "cancel_grace_minutes", "INT NOT NULL DEFAULT 0");
            ok &= addColumn("reservations", "cancel_fee_amount", "DECIMAL(10,2) NULL");
            ok &= addColumn("reservations", "cancel_fee_unpaid", "DECIMAL(10,2) NULL");
            ready = ok;
            if (!ok) log.warn("Cancellation fee columns are incomplete; no cancellation fee is taken.");
        } catch (Throwable error) {
            ready = false;
            log.warn("Cancellation fee columns could not be prepared; no fee is taken: {}", error.getMessage());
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
