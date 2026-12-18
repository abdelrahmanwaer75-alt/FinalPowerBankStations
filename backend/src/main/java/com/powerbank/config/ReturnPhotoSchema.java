package com.powerbank.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Return photos now live in the database and a return waits in AWAITING_PHOTOS
 * until its first photo arrives. Both need a schema fix at startup, the same way
 * the fee columns do, because the deployment has no separate migration step.
 */
@Component
public class ReturnPhotoSchema {

    private static final Logger log = LoggerFactory.getLogger(ReturnPhotoSchema.class);

    private final JdbcTemplate jdbc;

    public ReturnPhotoSchema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    void ensureReturnPhotoStorage() {
        try {
            String type = jdbc.queryForObject(
                    "SELECT COLUMN_TYPE FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() "
                            + "AND TABLE_NAME='returns' AND COLUMN_NAME='status'", String.class);
            if (type != null && !type.contains("AWAITING_PHOTOS")) {
                jdbc.execute("ALTER TABLE returns MODIFY COLUMN status "
                        + "ENUM('AWAITING_PHOTOS','PENDING_REVIEW','APPROVED','REQUIRES_MANUAL_REVIEW','REJECTED') "
                        + "NOT NULL DEFAULT 'PENDING_REVIEW'");
                log.info("Added AWAITING_PHOTOS to returns.status");
            }
        } catch (Exception e) {
            log.warn("Could not extend returns.status: {}", e.getMessage());
        }
        try {
            jdbc.execute("CREATE TABLE IF NOT EXISTS inspection_image_data ("
                    + "image_id BIGINT NOT NULL PRIMARY KEY, "
                    + "content LONGBLOB NOT NULL"
                    + ") ENGINE=InnoDB");
        } catch (Exception e) {
            log.warn("Could not create inspection_image_data: {}", e.getMessage());
        }
        // Returns queued before photos were required sit in the staff queue with nothing to review.
        try {
            int moved = jdbc.update("UPDATE returns r SET r.status='AWAITING_PHOTOS' "
                    + "WHERE r.status='PENDING_REVIEW' AND NOT EXISTS ("
                    + "SELECT 1 FROM inspection_images i WHERE i.owner_type='RETURN' AND i.owner_id=r.id)");
            if (moved > 0) {
                log.info("Moved {} photo-less returns back to AWAITING_PHOTOS", moved);
            }
        } catch (Exception e) {
            log.warn("Could not move photo-less returns: {}", e.getMessage());
        }
    }
}
