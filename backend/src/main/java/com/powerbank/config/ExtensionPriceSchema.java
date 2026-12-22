package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * What an extra hour costs on a rental that is already running. One nullable column: when it is
 * empty the extension keeps using the normal hourly price, so the deploy changes nothing until
 * the owner sets a number.
 */
@Component
public class ExtensionPriceSchema {

    private static final Logger log = LoggerFactory.getLogger(ExtensionPriceSchema.class);

    private final JdbcTemplate jdbc;

    public ExtensionPriceSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureExtensionPriceColumn() {
        try {
            Integer present = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() "
                            + "AND TABLE_NAME='wallet_settings' AND COLUMN_NAME='extension_hour_price'", Integer.class);
            if (present != null && present > 0) return;
            jdbc.execute("ALTER TABLE wallet_settings ADD COLUMN extension_hour_price DECIMAL(10,2) NULL");
            log.info("Added column wallet_settings.extension_hour_price");
        } catch (Exception e) {
            log.warn("Could not add wallet_settings.extension_hour_price: {}", e.getMessage());
        }
    }
}
