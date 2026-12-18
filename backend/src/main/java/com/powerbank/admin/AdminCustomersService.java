package com.powerbank.admin;

import com.powerbank.dto.PageResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every customer, with the numbers the customer sees on their own pages.
 *
 * The balance and the gift balance are read from the wallet account, the points from
 * the point entries, and what they spent from the wallet's own movements - the same
 * rows the customer's wallet and points pages are built from. Nothing here is a second
 * calculation of a number that already exists somewhere else.
 */
@Service
public class AdminCustomersService {

    private static final String AGGREGATES = """
            COALESCE(w.balance, 0) AS balance,
            COALESCE(w.gift_balance, 0) AS gift_balance,
            COALESCE((SELECT SUM(p.points) FROM point_entries p WHERE p.user_id = u.id), 0) AS points,
            COALESCE((SELECT -SUM(e.amount) FROM wallet_entries e
                      WHERE e.user_id = u.id AND e.amount < 0), 0) AS spent,
            (SELECT COUNT(*) FROM rentals r WHERE r.user_id = u.id) AS rentals,
            (SELECT MAX(r.start_time) FROM rentals r WHERE r.user_id = u.id) AS last_rental
            """;

    private final JdbcTemplate jdbc;
    private final AdminAccess access;

    public AdminCustomersService(JdbcTemplate jdbc, AdminAccess access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> overview(long actorId, String search, int page, int size) {
        access.requireSuperAdmin(actorId);
        int safeSize = Math.max(5, Math.min(size, 100));
        int safePage = Math.max(0, page);
        String term = search == null ? "" : search.trim().toLowerCase();
        boolean filtered = !term.isEmpty();
        String like = "%" + term + "%";

        String where = "WHERE u.space = 'CUSTOMER'"
                + (filtered
                ? " AND (LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ? OR COALESCE(u.phone,'') LIKE ?)"
                : "");
        Object[] args = filtered ? new Object[]{like, like, like} : new Object[]{};

        Long total = filtered
                ? jdbc.queryForObject("SELECT COUNT(*) FROM users u " + where, Long.class, args)
                : jdbc.queryForObject("SELECT COUNT(*) FROM users u " + where, Long.class);
        long totalElements = total == null ? 0 : total;

        Object[] pageArgs = new Object[args.length + 2];
        System.arraycopy(args, 0, pageArgs, 0, args.length);
        pageArgs[args.length] = safeSize;
        pageArgs[args.length + 1] = (long) safePage * safeSize;

        List<Map<String, Object>> rows = jdbc.query(
                "SELECT u.id, u.full_name, u.email, u.phone, u.account_status, u.created_at, u.last_login_at, "
                        + AGGREGATES
                        + " FROM users u LEFT JOIN wallet_accounts w ON w.user_id = u.id "
                        + where + " ORDER BY u.id DESC LIMIT ? OFFSET ?",
                (rs, i) -> row(rs), pageArgs);

        int totalPages = safeSize == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        return Map.of(
                "summary", summary(),
                "page", new PageResponse<>(rows, safePage, safeSize, totalElements, totalPages));
    }

    /** The whole customer base in one line, for the top of the page. */
    @Transactional(readOnly = true)
    public Map<String, Object> summary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        Integer customers = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE space = 'CUSTOMER'", Integer.class);
        Integer active = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE space = 'CUSTOMER' AND account_status = 'ACTIVE'", Integer.class);
        BigDecimal balances = jdbc.queryForObject(
                "SELECT COALESCE(SUM(w.balance), 0) FROM users u JOIN wallet_accounts w ON w.user_id = u.id "
                        + "WHERE u.space = 'CUSTOMER'", BigDecimal.class);
        BigDecimal gift = jdbc.queryForObject(
                "SELECT COALESCE(SUM(w.gift_balance), 0) FROM users u JOIN wallet_accounts w ON w.user_id = u.id "
                        + "WHERE u.space = 'CUSTOMER'", BigDecimal.class);
        BigDecimal spent = jdbc.queryForObject(
                "SELECT COALESCE(-SUM(e.amount), 0) FROM users u JOIN wallet_entries e ON e.user_id = u.id "
                        + "WHERE u.space = 'CUSTOMER' AND e.amount < 0", BigDecimal.class);
        Long points = jdbc.queryForObject(
                "SELECT COALESCE(SUM(p.points), 0) FROM users u JOIN point_entries p ON p.user_id = u.id "
                        + "WHERE u.space = 'CUSTOMER'", Long.class);
        summary.put("customers", customers == null ? 0 : customers);
        summary.put("active", active == null ? 0 : active);
        summary.put("balance", balances == null ? BigDecimal.ZERO : balances);
        summary.put("giftBalance", gift == null ? BigDecimal.ZERO : gift);
        summary.put("spent", spent == null ? BigDecimal.ZERO : spent);
        summary.put("points", points == null ? 0 : points);
        return summary;
    }

    private Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getLong("id"));
        row.put("fullName", rs.getString("full_name"));
        row.put("email", rs.getString("email"));
        row.put("phone", rs.getString("phone"));
        row.put("status", rs.getString("account_status"));
        row.put("joinedAt", text(rs.getTimestamp("created_at")));
        row.put("lastLoginAt", text(rs.getTimestamp("last_login_at")));
        row.put("balance", rs.getBigDecimal("balance"));
        row.put("giftBalance", rs.getBigDecimal("gift_balance"));
        row.put("points", rs.getLong("points"));
        row.put("spent", rs.getBigDecimal("spent"));
        row.put("rentals", rs.getLong("rentals"));
        row.put("lastRentalAt", text(rs.getTimestamp("last_rental")));
        return row;
    }

    private static String text(Timestamp value) {
        return value == null ? null : value.toInstant().toString();
    }
}
