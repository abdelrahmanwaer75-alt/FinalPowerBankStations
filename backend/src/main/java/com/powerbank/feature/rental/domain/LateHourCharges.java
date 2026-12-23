package com.powerbank.feature.rental.domain;

import com.powerbank.config.LateChargeSchema;
import com.powerbank.feature.notification.domain.NotificationPort;
import com.powerbank.feature.wallet.domain.WalletService;
import com.powerbank.feature.wallet.domain.WalletSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * The late fee, hour by hour, while the PowerBank is still out.
 *
 * The countdown on the page runs to the hours the customer bought. Once those run out the
 * site shows the time counting up instead, and this job is what makes that time cost money
 * on the server: every whole hour past the booked end is taken from the wallet as it passes,
 * whether or not the page is open. An hour the wallet cannot cover is left owed on the rental,
 * exactly like the time a return still owes, so a closed browser never hides the charge.
 */
@Component
public class LateHourCharges {

    private static final Logger log = LoggerFactory.getLogger(LateHourCharges.class);

    private final JdbcTemplate jdbc;
    private final WalletSettings settings;
    private final WalletService wallet;
    private final NotificationPort notifications;

    public LateHourCharges(JdbcTemplate jdbc, WalletSettings settings, WalletService wallet,
                           NotificationPort notifications) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.wallet = wallet;
        this.notifications = notifications;
    }

    @Scheduled(fixedDelayString = "PT1M")
    public void chargeEachLateHour() {
        if (!LateChargeSchema.ready) return;
        BigDecimal perHour = settings.current().lateFeePerHour();
        int graceMinutes = settings.current().lateGraceMinutes();
        if (perHour == null || perHour.signum() <= 0) return;
        List<Row> running;
        try {
            running = jdbc.query("SELECT id, user_id, start_time, planned_minutes, late_hours_charged, "
                            + "outstanding_amount FROM rentals WHERE status = 'ACTIVE' "
                            + "AND planned_minutes IS NOT NULL AND start_time IS NOT NULL",
                    (rs, i) -> new Row(rs.getLong("id"), rs.getLong("user_id"),
                            rs.getTimestamp("start_time").toInstant(), rs.getInt("planned_minutes"),
                            rs.getInt("late_hours_charged"),
                            rs.getBigDecimal("outstanding_amount") == null
                                    ? BigDecimal.ZERO : rs.getBigDecimal("outstanding_amount")));
        } catch (Exception e) {
            log.warn("Could not read running rentals for the late-hour charge: {}", e.getMessage());
            return;
        }
        Instant now = Instant.now();
        for (Row row : running) {
            // The owner's grace period runs from the booked end before any late hour counts.
            Instant plannedEnd = row.startTime().plus(Duration.ofMinutes(row.plannedMinutes() + graceMinutes));
            long lateSeconds = Duration.between(plannedEnd, now).getSeconds();
            if (lateSeconds <= 0) continue;
            // The hour that has just started is due now, not an hour later: the first late hour
            // is taken the moment the grace ends, and every later one at its own first second.
            int dueHours = (int) (lateSeconds / 3600) + 1;
            int newHours = dueHours - row.chargedHours();
            if (newHours <= 0) continue;
            for (int hour = 1; hour <= newHours; hour++) {
                chargeOneHour(row, perHour, row.chargedHours() + hour);
            }
        }
    }

    /** One hour, taken as far as the wallet covers it; the rest stays owed on the rental. */
    private void chargeOneHour(Row row, BigDecimal perHour, int hourNumber) {
        BigDecimal taken = BigDecimal.ZERO;
        try {
            taken = wallet.chargeUpTo(row.userId(), perHour, WalletService.LATE_FEE, row.id(),
                    "Late hour " + hourNumber);
        } catch (RuntimeException error) {
            log.warn("Could not take the late hour {} for rental {}: {}", hourNumber, row.id(),
                    error.getMessage());
            return;
        }
        BigDecimal unpaid = perHour.subtract(taken);
        try {
            jdbc.update("UPDATE rentals SET late_hours_charged = ?, "
                            + "outstanding_amount = COALESCE(outstanding_amount, 0) + ? WHERE id = ?",
                    hourNumber, unpaid, row.id());
        } catch (Exception error) {
            log.warn("Could not record late hour {} for rental {}: {}", hourNumber, row.id(),
                    error.getMessage());
            return;
        }
        try {
            notifications.notifyInApp(row.userId(), "غرامة تأخير — ساعة " + hourNumber,
                    "الباور بانك متأخر " + hourNumber + " ساعة. تم خصم " + taken.toPlainString()
                            + " جنيه من محفظتك"
                            + (unpaid.signum() > 0
                                    ? "، وفاضل " + unpaid.toPlainString() + " جنيه مستحقة." : ".")
                            + " رجّعه عشان الغرامة تقف.");
        } catch (RuntimeException ignored) {
            // A missing notice must never stop the charge.
        }
    }

    private record Row(long id, long userId, Instant startTime, int plannedMinutes, int chargedHours,
                       BigDecimal outstanding) {}
}
