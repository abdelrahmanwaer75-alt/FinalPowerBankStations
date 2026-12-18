package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Profile photos live in the database, not on the container disk, so a redeploy
 * cannot lose them. The deployment has no separate migration step, so the table
 * is created at start-up the same way the return photo storage is.
 */
@Component
public class AvatarSchema {

    private static final Logger log = LoggerFactory.getLogger(AvatarSchema.class);

    private final JdbcTemplate jdbc;

    public AvatarSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureAvatarStorage() {
        String columns = "user_id BIGINT UNSIGNED NOT NULL PRIMARY KEY, "
                + "mime_type VARCHAR(50) NOT NULL, "
                + "file_size INT UNSIGNED NOT NULL, "
                + "revision INT UNSIGNED NOT NULL DEFAULT 1, "
                + "content LONGBLOB NOT NULL, "
                + "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP";
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS customer_avatars (" + columns + ", "
                    + "CONSTRAINT fk_avatar_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE"
                    + ") ENGINE=InnoDB");
        } catch (Exception first) {
            // The table is what matters; the foreign key is a convenience.
            log.warn("Could not create customer_avatars with its foreign key: {}", first.getMessage());
            try {
                jdbc.execute("CREATE TABLE IF NOT EXISTS customer_avatars (" + columns + ") ENGINE=InnoDB");
            } catch (Exception second) {
                log.warn("Could not create customer_avatars: {}", second.getMessage());
            }
        }
    }
}
