package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * A return keeps its money until a person has looked at the photos: the refund it
 * earns and the time it still owes are written on the return row and only moved
 * when staff decide. The damage fee is one more number the owner sets.
 */
@Component
public class ReturnSettlementSchema {

    private static final Logger log = LoggerFactory.getLogger(ReturnSettlementSchema.class);

    private final JdbcTemplate jdbc;

    public ReturnSettlementSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureSettlementColumns() {
        addColumn("returns", "held_refund", "DECIMAL(10,2) NOT NULL DEFAULT 0.00");
        addColumn("returns", "held_charge", "DECIMAL(10,2) NOT NULL DEFAULT 0.00");
        addColumn("wallet_settings", "damage_fee", "DECIMAL(10,2) NOT NULL DEFAULT 100.00");
    }

    private void addColumn(String table, String column, String definition) {
        try {
            Integer present = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() "
                            + "AND TABLE_NAME=? AND COLUMN_NAME=?",
                    Integer.class, table, column);
            if (present != null && present == 0) {
                jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
                log.info("Added {}.{}", table, column);
            }
        } catch (Exception e) {
            log.warn("Could not add {}.{}: {}", table, column, e.getMessage());
        }
    }
}
