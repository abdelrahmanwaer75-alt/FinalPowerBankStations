package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The numbers the browser measures for a crack complaint (and for the photos a
 * customer sends back with a return) get their own columns, so staff can sort,
 * filter and report on them instead of reading them out of a text description.
 *
 * The deployment has no separate migration step, so the columns are added at
 * start-up the same way the fee and return-photo columns are. Every step is
 * best effort: a failure leaves {@link #ready} false, and the rest of the app
 * then reads and writes the plain ticket without the measured numbers rather
 * than failing.
 */
@Component
public class CrackMeasureSchema {

    private static final Logger log = LoggerFactory.getLogger(CrackMeasureSchema.class);

    /** True once every measured-number column is known to exist. */
    public static volatile boolean ready = false;

    private final JdbcTemplate jdbc;

    public CrackMeasureSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Never throws: a start-up schema step that fails must leave the application
     * running on the columns it already has, not stop it. Everything that uses
     * these columns checks {@link #ready} first.
     */
    @PostConstruct
    void ensureCrackMeasureColumns() {
        try {
            boolean ok = true;
            ok &= addColumn("maintenance_requests", "crack_percent", "DECIMAL(5,2) NULL");
            ok &= addColumn("maintenance_requests", "crack_regions", "INT NULL");
            ok &= addColumn("maintenance_requests", "crack_largest_area_pct", "DECIMAL(5,2) NULL");
            ok &= addColumn("maintenance_requests", "crack_photos", "INT NULL");
            ok &= addColumn("maintenance_requests", "analysis_width", "INT NULL");
            ok &= addColumn("maintenance_requests", "crack_method", "VARCHAR(40) NULL");
            ok &= addColumn("returns", "crack_percent", "DECIMAL(5,2) NULL");
            ok &= addColumn("returns", "crack_regions", "INT NULL");
            ok &= addColumn("returns", "crack_photos", "INT NULL");
            ready = ok;
            if (!ok) log.warn("Crack measurement columns are incomplete; complaints keep their plain ticket.");
        } catch (Throwable error) {
            // A missing grant, a locked table, a driver surprise: the site keeps working.
            ready = false;
            log.warn("Crack measurement columns could not be prepared; the site runs without them: {}",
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
