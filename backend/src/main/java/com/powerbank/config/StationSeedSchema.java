package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Seeded stations carry the key of the seed that created them, so one action can
 * find every one of them again and remove them, and nothing that was entered by
 * hand is ever touched.
 */
@Component
public class StationSeedSchema {

    private static final Logger log = LoggerFactory.getLogger(StationSeedSchema.class);

    private final JdbcTemplate jdbc;

    public StationSeedSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureSeedColumn() {
        try {
            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() "
                            + "AND TABLE_NAME = 'stations' AND COLUMN_NAME = 'seed_key'", Integer.class);
            if (count != null && count == 0) {
                jdbc.execute("ALTER TABLE stations ADD COLUMN seed_key VARCHAR(64) NULL");
                jdbc.execute("CREATE INDEX idx_station_seed ON stations (seed_key)");
                log.info("Added stations.seed_key");
            }
        } catch (Exception e) {
            log.warn("Could not add stations.seed_key: {}", e.getMessage());
        }
    }
}
