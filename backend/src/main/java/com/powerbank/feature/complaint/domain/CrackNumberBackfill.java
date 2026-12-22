package com.powerbank.feature.complaint.domain;

import com.powerbank.config.CrackMeasureSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Complaints filed before the measured numbers had columns still carry them in
 * the ticket description, which is what the service has always written there.
 * This reads those numbers back into the columns, so the old tickets can be
 * filtered and reported on like the new ones.
 *
 * Nothing is re-measured and no photo is needed: a ticket whose description has
 * no numbers is left as it is and named in the log. The priority of an old
 * ticket is not touched either, because it was a person's view at the time.
 */
@Component
public class CrackNumberBackfill {

    private static final Logger log = LoggerFactory.getLogger(CrackNumberBackfill.class);

    private static final Pattern PERCENT =
            Pattern.compile("نسبة التشققات:\\s*([0-9]+(?:\\.[0-9]+)?)\\s*%");
    private static final Pattern REGIONS =
            Pattern.compile("الأجسام المكتشفة:\\s*([0-9]+)");
    private static final Pattern LARGEST =
            Pattern.compile("أكبر منطقة:\\s*([0-9]+(?:\\.[0-9]+)?)\\s*%");

    public record Summary(int updated, int unreadable) {}

    private final JdbcTemplate jdbc;

    public CrackNumberBackfill(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        CompletableFuture.runAsync(() -> {
            try {
                Summary summary = run();
                if (summary.updated() > 0 || summary.unreadable() > 0) {
                    log.info("Crack numbers backfilled: {} tickets updated, {} without numbers in the text",
                            summary.updated(), summary.unreadable());
                }
            } catch (Exception e) {
                log.warn("Crack number backfill did not run: {}", e.getMessage());
            }
        });
    }

    public Summary run() {
        if (!CrackMeasureSchema.ready) return new Summary(0, 0);
        List<Row> rows;
        try {
            rows = jdbc.query("""
                    SELECT id, reference, issue_description FROM maintenance_requests
                    WHERE crack_percent IS NULL
                      AND issue_description LIKE '%نسبة التشققات%'
                    """, (rs, index) -> new Row(rs.getLong(1), rs.getString(2), rs.getString(3)));
        } catch (Exception e) {
            return new Summary(0, 0);
        }
        int updated = 0;
        int unreadable = 0;
        for (Row row : rows) {
            Double percent = percentOf(row.description());
            if (percent == null) {
                unreadable++;
                log.warn("Ticket {} mentions crack numbers that cannot be read", row.reference());
                continue;
            }
            try {
                jdbc.update("UPDATE maintenance_requests SET crack_percent=?, crack_regions=?, "
                                + "crack_largest_area_pct=? WHERE id=?",
                        percent, regionsOf(row.description()), largestOf(row.description()), row.id());
                updated++;
            } catch (Exception e) {
                log.warn("Could not backfill ticket {}: {}", row.reference(), e.getMessage());
            }
        }
        return new Summary(updated, unreadable);
    }

    /** The percentage the description states, or null when it states none. */
    public static Double percentOf(String description) {
        return number(PERCENT, description);
    }

    /** The largest region, which only the newer descriptions mention. */
    public static Double largestOf(String description) {
        return number(LARGEST, description);
    }

    /** The region count the description states, or null when it states none. */
    public static Integer regionsOf(String description) {
        if (description == null) return null;
        Matcher matcher = REGIONS.matcher(description);
        if (!matcher.find()) return null;
        try {
            return Integer.valueOf(matcher.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Double number(Pattern pattern, String description) {
        if (description == null) return null;
        Matcher matcher = pattern.matcher(description);
        if (!matcher.find()) return null;
        try {
            double value = Double.parseDouble(matcher.group(1));
            if (value < 0 || value > 100) return null;
            return Math.round(value * 100d) / 100d;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    record Row(long id, String reference, String description) {}
}
