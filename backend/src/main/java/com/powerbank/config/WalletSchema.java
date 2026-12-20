package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The wallet is money, so the tables are created at start-up the same way the
 * return photo storage is, and the one settings row is seeded with the numbers
 * the owner described. Everything an administrator can change lives in that row,
 * not in code.
 */
@Component
public class WalletSchema {

    private static final Logger log = LoggerFactory.getLogger(WalletSchema.class);

    private final JdbcTemplate jdbc;

    public WalletSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureWalletStorage() {
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS wallet_accounts ("
                    + "user_id BIGINT UNSIGNED NOT NULL PRIMARY KEY, "
                    + "balance DECIMAL(10,2) NOT NULL DEFAULT 0.00, "
                    + "gift_balance DECIMAL(10,2) NOT NULL DEFAULT 0.00, "
                    + "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP"
                    + ") ENGINE=InnoDB");
        } catch (Exception e) {
            log.warn("Could not create wallet_accounts: {}", e.getMessage());
        }
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS wallet_entries ("
                    + "id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY, "
                    + "user_id BIGINT UNSIGNED NOT NULL, "
                    + "kind VARCHAR(30) NOT NULL, "
                    + "amount DECIMAL(10,2) NOT NULL, "
                    + "balance_after DECIMAL(10,2) NOT NULL, "
                    + "rental_id BIGINT UNSIGNED NULL, "
                    + "reservation_id BIGINT UNSIGNED NULL, "
                    + "topup_id BIGINT UNSIGNED NULL, "
                    + "note VARCHAR(200) NULL, "
                    + "created_by BIGINT UNSIGNED NULL, "
                    + "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, "
                    + "INDEX idx_wallet_entry_user (user_id, created_at)"
                    + ") ENGINE=InnoDB");
        } catch (Exception e) {
            log.warn("Could not create wallet_entries: {}", e.getMessage());
        }
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS wallet_topups ("
                    + "id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY, "
                    + "user_id BIGINT UNSIGNED NOT NULL, "
                    + "amount DECIMAL(10,2) NOT NULL, "
                    + "method VARCHAR(30) NOT NULL, "
                    + "reference VARCHAR(120) NULL, "
                    + "note VARCHAR(300) NULL, "
                    + "status VARCHAR(20) NOT NULL DEFAULT 'PENDING', "
                    + "admin_note VARCHAR(300) NULL, "
                    + "decided_by BIGINT UNSIGNED NULL, "
                    + "decided_at TIMESTAMP NULL, "
                    + "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, "
                    + "INDEX idx_topup_status (status, created_at), "
                    + "INDEX idx_topup_user (user_id, created_at)"
                    + ") ENGINE=InnoDB");
        } catch (Exception e) {
            log.warn("Could not create wallet_topups: {}", e.getMessage());
        }
        // The rental needs the hours the customer bought and what they paid up front.
        try {
            addColumn("rentals", "planned_minutes", "INT NULL");
            addColumn("rentals", "prepaid_amount", "DECIMAL(10,2) NULL");
            addColumn("rentals", "outstanding_amount", "DECIMAL(10,2) NULL");
            addColumn("rentals", "balance_warned_at", "TIMESTAMP NULL");
            addColumn("wallet_settings", "early_return_fee_percent", "DECIMAL(5,2) NOT NULL DEFAULT 15.00");
            addColumn("wallet_entries", "reversal_of_entry_id", "BIGINT NULL");
        } catch (Exception e) {
            log.warn("Could not add the wallet columns to rentals: {}", e.getMessage());
        }
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS wallet_settings ("
                    + "id INT NOT NULL PRIMARY KEY, "
                    + "hourly_price DECIMAL(10,2) NOT NULL DEFAULT 5.00, "
                    + "reserve_fee DECIMAL(10,2) NOT NULL DEFAULT 5.00, "
                    + "late_fee_per_hour DECIMAL(10,2) NOT NULL DEFAULT 10.00, "
                    + "warn_minutes_before INT NOT NULL DEFAULT 20, "
                    + "min_hours INT NOT NULL DEFAULT 1, "
                    + "max_hours INT NOT NULL DEFAULT 12, "
                    + "min_topup DECIMAL(10,2) NOT NULL DEFAULT 20.00, "
                    + "max_topup DECIMAL(10,2) NOT NULL DEFAULT 500.00, "
                    + "min_balance_to_rent DECIMAL(10,2) NOT NULL DEFAULT 0.00, "
                    + "enabled TINYINT(1) NOT NULL DEFAULT 0, "
                    + "gift_per_point DECIMAL(10,4) NOT NULL DEFAULT 0.0500, "
                    + "early_return_fee_percent DECIMAL(5,2) NOT NULL DEFAULT 15.00, "
                    + "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP"
                    + ") ENGINE=InnoDB");
            jdbc.update("INSERT IGNORE INTO wallet_settings (id) VALUES (1)");
            addColumn("wallet_accounts", "gift_balance", "DECIMAL(10,2) NOT NULL DEFAULT 0.00");
            // The wallet ships switched off: nothing is charged until the owner turns it on.
            addColumn("wallet_settings", "enabled", "TINYINT(1) NOT NULL DEFAULT 0");
            // Gift balance earned from points: five piastres for every point by default.
            addColumn("wallet_settings", "gift_per_point", "DECIMAL(10,4) NOT NULL DEFAULT 0.0500");
        } catch (Exception e) {
            log.warn("Could not create wallet_settings: {}", e.getMessage());
        }
    }

    private void addColumn(String table, String column, String definition) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() "
                        + "AND TABLE_NAME = ? AND COLUMN_NAME = ?", Integer.class, table, column);
        if (count == null || count == 0) {
            jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            log.info("Added {}.{}", table, column);
        }
    }
}
