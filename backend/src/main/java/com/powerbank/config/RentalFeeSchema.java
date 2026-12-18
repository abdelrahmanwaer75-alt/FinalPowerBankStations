package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Adds the two fee columns the rental rows now carry. Done in code because the
 * deployment has no separate migration step, the same way the other small
 * schema fixes are applied. A failure only disables fee recording.
 */
@Component
public class RentalFeeSchema {

    private static final Logger log = LoggerFactory.getLogger(RentalFeeSchema.class);

    private final JdbcTemplate jdbc;

    public RentalFeeSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureFeeColumns() {
        for (String column : new String[]{"reservation_fee", "late_fee"}) {
            try {
                Integer present = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() "
                                + "AND TABLE_NAME='rentals' AND COLUMN_NAME=?",
                        Integer.class, column);
                if (present != null && present == 0) {
                    jdbc.execute("ALTER TABLE rentals ADD COLUMN " + column
                            + " DECIMAL(10,2) NOT NULL DEFAULT 0.00");
                    log.info("Added rentals.{}", column);
                }
            } catch (Exception e) {
                log.warn("Could not add rentals.{}: {}", column, e.getMessage());
            }
        }
    }
}
