package com.powerbank.feature.admin.domain;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Clearing the points every customer has earned.
 *
 * Points only: the ledger keeps every row it ever had, and the reset adds one balancing row per
 * account, so the history still explains the total. The wallet tables are never touched — money
 * that came from points is already in the wallet and stays there.
 */
@Service
@Transactional
public class PointsResetService {

    public static final String REASON_RESET = "ADMIN_RESET";

    private final JdbcTemplate jdbc;

    public PointsResetService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Every account's points and the baseline that was already paid out, for keeping a copy first. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> snapshot() {
        List<Map<String, Object>> rows = new ArrayList<>();
        jdbc.query("SELECT u.id, u.email, COALESCE(SUM(p.points), 0) AS points, u.points_converted_baseline "
                        + "FROM users u LEFT JOIN point_entries p ON p.user_id = u.id "
                        + "GROUP BY u.id, u.email, u.points_converted_baseline ORDER BY u.id",
                rs -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("userId", rs.getLong("id"));
                    row.put("email", rs.getString("email"));
                    row.put("points", rs.getLong("points"));
                    row.put("convertedBaseline", rs.getLong("points_converted_baseline"));
                    rows.add(row);
                });
        return rows;
    }

    /** The same snapshot as CSV, so it can be saved as a file before anything is cleared. */
    @Transactional(readOnly = true)
    public String snapshotCsv() {
        StringBuilder csv = new StringBuilder("user_id,email,points,converted_baseline\n");
        for (Map<String, Object> row : snapshot()) {
            String email = String.valueOf(row.get("email") == null ? "" : row.get("email"));
            csv.append(row.get("userId")).append(',')
                    .append('"').append(email.replace("\"", "\"\"")).append('"').append(',')
                    .append(row.get("points")).append(',')
                    .append(row.get("convertedBaseline")).append('\n');
        }
        return csv.toString();
    }

    /**
     * Puts every account's points back to zero and forgets the baseline, in one transaction.
     * Returns how many accounts moved and how many points left them.
     */
    public Map<String, Object> resetAll(long actorId) {
        Long totalBefore = jdbc.queryForObject(
                "SELECT COALESCE(SUM(points), 0) FROM point_entries", Long.class);
        long pointsBefore = totalBefore == null ? 0 : totalBefore;

        // The totals are read through a derived table: MySQL will not take an INSERT that selects
        // straight out of the table it is writing to.
        int accounts = jdbc.update(
                "INSERT INTO point_entries (user_id, points, reason, rental_id, created_at) "
                        + "SELECT owed.user_id, -owed.total, ?, NULL, CURRENT_TIMESTAMP FROM ("
                        + "SELECT user_id, SUM(points) AS total FROM point_entries "
                        + "GROUP BY user_id HAVING SUM(points) <> 0"
                        + ") owed",
                REASON_RESET);
        int baselines = jdbc.update(
                "UPDATE users SET points_converted_baseline = 0 WHERE points_converted_baseline <> 0");

        Long totalAfter = jdbc.queryForObject(
                "SELECT COALESCE(SUM(points), 0) FROM point_entries", Long.class);
        long pointsAfter = totalAfter == null ? 0 : totalAfter;
        long removed = pointsBefore - pointsAfter;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("accounts", accounts);
        result.put("baselinesCleared", baselines);
        result.put("pointsRemoved", removed);
        result.put("pointsLeft", pointsAfter);

        // Written on this same connection: AuditService opens its own transaction, and its
        // foreign key to users waits on the rows this one has just updated until it times out.
        // audit_logs.details is a JSON column, so the text has to be JSON.
        jdbc.update("INSERT INTO audit_logs (actor_user_id, action, entity_type, entity_id, result, "
                        + "ip_address, details, created_at) VALUES (?, ?, ?, NULL, 'SUCCESS', NULL, ?, CURRENT_TIMESTAMP)",
                actorId, "POINTS_RESET", "point_entries",
                "{\"accounts\":" + accounts + ",\"pointsRemoved\":" + removed
                        + ",\"baselinesCleared\":" + baselines + "}");
        return result;
    }
}
