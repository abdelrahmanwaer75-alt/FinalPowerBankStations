package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Every station is written in both languages. The Arabic and English columns sit
 * beside the plain ones, which keep the English text so anything that still reads
 * them shows something sensible.
 */
@Component
public class StationLocalizationSchema {

    private static final Logger log = LoggerFactory.getLogger(StationLocalizationSchema.class);

    private final JdbcTemplate jdbc;

    public StationLocalizationSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureLanguageColumns() {
        List<String[]> columns = List.of(
                new String[]{"name_ar", "VARCHAR(120) NULL"},
                new String[]{"name_en", "VARCHAR(120) NULL"},
                new String[]{"address_ar", "VARCHAR(255) NULL"},
                new String[]{"address_en", "VARCHAR(255) NULL"},
                new String[]{"city_ar", "VARCHAR(100) NULL"},
                new String[]{"city_en", "VARCHAR(100) NULL"},
                new String[]{"description_ar", "TEXT NULL"},
                new String[]{"description_en", "TEXT NULL"});
        for (String[] column : columns) {
            try {
                Integer count = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() "
                                + "AND TABLE_NAME = 'stations' AND COLUMN_NAME = ?", Integer.class, column[0]);
                if (count != null && count == 0) {
                    jdbc.execute("ALTER TABLE stations ADD COLUMN " + column[0] + " " + column[1]);
                    log.info("Added stations.{}", column[0]);
                }
            } catch (Exception e) {
                log.warn("Could not add stations.{}: {}", column[0], e.getMessage());
            }
        }
    }
}
