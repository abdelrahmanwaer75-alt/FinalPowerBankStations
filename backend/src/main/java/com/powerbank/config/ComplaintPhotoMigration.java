package com.powerbank.config;

import com.powerbank.feature.returnflow.data.InspectionImageData;
import com.powerbank.feature.returnflow.data.InspectionImageDataRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Complaint photos used to be written to the container disk, which Railway
 * replaces on every deploy. New ones go into inspection_image_data; this moves
 * the old ones there too, so the photos that are already attached to a ticket
 * survive the next release.
 *
 * It runs once in the background after start-up, reads only rows that have no
 * stored bytes yet, and never deletes the file it copied: the disk copy stays
 * as a second chance until the next deploy clears it anyway.
 */
@Component
public class ComplaintPhotoMigration {

    private static final Logger log = LoggerFactory.getLogger(ComplaintPhotoMigration.class);

    /** What the run found, so the start-up log says whether anything is still at risk. */
    public record Summary(int migrated, int missing, int failed) {}

    private final JdbcTemplate jdbc;
    private final InspectionImageDataRepository blobs;
    private final Path root;

    public ComplaintPhotoMigration(JdbcTemplate jdbc, InspectionImageDataRepository blobs,
                                   @Value("${app.uploads.dir}") String uploadDir) {
        this.jdbc = jdbc;
        this.blobs = blobs;
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        CompletableFuture.runAsync(() -> {
            try {
                Summary summary = migrateAll();
                if (summary.migrated() > 0 || summary.missing() > 0) {
                    log.info("Complaint photos moved into the database: {} migrated, {} missing, {} failed",
                            summary.migrated(), summary.missing(), summary.failed());
                }
            } catch (Exception e) {
                log.warn("Complaint photo migration did not run: {}", e.getMessage());
            }
        });
    }

    public Summary migrateAll() {
        List<Row> rows;
        try {
            rows = jdbc.query("""
                    SELECT i.id, i.file_path FROM inspection_images i
                    LEFT JOIN inspection_image_data d ON d.image_id = i.id
                    WHERE i.owner_type = 'COMPLAINT'
                      AND d.image_id IS NULL
                      AND i.file_path NOT LIKE 'db/%'
                    """, (rs, index) -> new Row(rs.getLong(1), rs.getString(2)));
        } catch (Exception e) {
            // No table, or no complaints: nothing to move.
            return new Summary(0, 0, 0);
        }
        int migrated = 0;
        int missing = 0;
        int failed = 0;
        for (Row row : rows) {
            Path file = row.path() == null ? null : root.resolve(row.path()).normalize();
            if (file == null || !file.startsWith(root) || !Files.isRegularFile(file)) {
                missing++;
                log.warn("Complaint photo {} points at a file that is no longer on disk: {}", row.id(), row.path());
                continue;
            }
            try {
                blobs.save(new InspectionImageData(row.id(), Files.readAllBytes(file)));
                migrated++;
            } catch (Exception e) {
                failed++;
                log.warn("Could not move complaint photo {}: {}", row.id(), e.getMessage());
            }
        }
        return new Summary(migrated, missing, failed);
    }

    record Row(long id, String path) {}
}
