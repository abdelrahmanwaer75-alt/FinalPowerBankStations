package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The photo of a transfer that comes with a top-up request. The bytes live in the
 * database for the same reason the return photos do: a redeploy must not lose them.
 */
@Component
public class WalletReceiptSchema {

    private static final Logger log = LoggerFactory.getLogger(WalletReceiptSchema.class);

    private final JdbcTemplate jdbc;

    public WalletReceiptSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureColumns() {
        add("receipt_mime", "VARCHAR(60) NULL");
        add("receipt_bytes", "MEDIUMBLOB NULL");
        add("receipt_at", "TIMESTAMP NULL");
    }

    private void add(String column, String definition) {
        try {
            Integer exists = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND TABLE_NAME = 'wallet_topups' AND COLUMN_NAME = ?",
                    Integer.class, column);
            if (exists == null || exists == 0) {
                jdbc.execute("ALTER TABLE wallet_topups ADD COLUMN " + column + " " + definition);
                log.info("Added wallet_topups.{}", column);
            }
        } catch (Exception e) {
            log.warn("Could not add wallet_topups.{}: {}", column, e.getMessage());
        }
    }
}
