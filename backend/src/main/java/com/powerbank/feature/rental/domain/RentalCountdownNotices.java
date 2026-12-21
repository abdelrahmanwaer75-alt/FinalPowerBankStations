package com.powerbank.feature.rental.domain;

import com.powerbank.feature.notification.domain.NotificationPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.wallet.domain.WalletSettings;

/**
 * The countdown notice. A rental is bought in hours, so the customer is warned
 * once, in the app only, when the time left reaches the number of minutes the
 * owner set (twenty by default) — before it runs into the late fee.
 */
@Component
public class RentalCountdownNotices {

    private static final Logger log = LoggerFactory.getLogger(RentalCountdownNotices.class);

    private final JdbcTemplate jdbc;
    private final WalletSettings settings;
    private final NotificationPort notifications;

    public RentalCountdownNotices(JdbcTemplate jdbc, WalletSettings settings, NotificationPort notifications) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.notifications = notifications;
    }

    @Scheduled(fixedDelayString = "PT1M")
    public void warnBeforeTimeRunsOut() {
        int warnMinutes = settings.current().warnMinutesBefore();
        if (warnMinutes <= 0) return;
        List<Row> running;
        try {
            running = jdbc.query("SELECT id, user_id, start_time, planned_minutes FROM rentals "
                            + "WHERE status = 'ACTIVE' AND planned_minutes IS NOT NULL AND balance_warned_at IS NULL",
                    (rs, i) -> new Row(rs.getLong("id"), rs.getLong("user_id"),
                            rs.getTimestamp("start_time").toInstant(), rs.getInt("planned_minutes")));
        } catch (Exception e) {
            log.warn("Could not read running rentals for the countdown notice: {}", e.getMessage());
            return;
        }
        Instant now = Instant.now();
        for (Row row : running) {
            long elapsed = Math.max(0, Duration.between(row.startTime(), now).getSeconds());
            long leftMinutes = (row.plannedMinutes() * 60L - elapsed) / 60;
            if (leftMinutes > warnMinutes) continue;
            String message = leftMinutes > 0
                    ? "About " + leftMinutes + " minutes left on your PowerBank. Return it before the time runs out to avoid the late fee."
                    : "Your rental time is up. Return the PowerBank now to stop the late fee.";
            try {
                notifications.notifyInApp(row.userId(), "Your rental is nearly over", message);
                jdbc.update("UPDATE rentals SET balance_warned_at = CURRENT_TIMESTAMP WHERE id = ?", row.id());
            } catch (Exception e) {
                log.warn("Could not send the countdown notice for rental {}: {}", row.id(), e.getMessage());
            }
        }
    }

    private record Row(long id, long userId, Instant startTime, int plannedMinutes) {}
}
