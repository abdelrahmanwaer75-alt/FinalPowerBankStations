package com.powerbank.feature.admin.domain;

import com.powerbank.shared.web.PageResponse;
import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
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

        String where = "WHERE u.space = 'CUSTOMER' AND u.deleted_at IS NULL"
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

    /**
     * Deletes a customer account without erasing its history.
     *
     * The account disappears: it cannot sign in, its sessions are revoked, and it leaves
     * the customer list. Everything it owns stays where it is - rentals, reservations,
     * wallet balance and movements, points, notices - because those records are the
     * business's own history too. Registering again with the same email brings the same
     * person back to that data instead of starting empty.
     */
    @Transactional
    public Map<String, Object> delete(long actorId, long userId) {
        access.requireSuperAdmin(actorId);
        List<String> blockers = blockers(userId);
        if (!blockers.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "CUSTOMER_IN_USE",
                    "This customer still has " + String.join(", ", blockers)
                            + ". Settle those first, then delete the account.");
        }
        List<String> spaces = jdbc.queryForList(
                "SELECT space FROM users WHERE id = ?", String.class, userId);
        if (spaces.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", "That account no longer exists.");
        }
        if (!"CUSTOMER".equalsIgnoreCase(spaces.get(0))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NOT_A_CUSTOMER",
                    "That is a staff account. Staff accounts are managed in Users & access.");
        }

        jdbc.update("UPDATE users SET deleted_at = CURRENT_TIMESTAMP WHERE id = ?", userId);
        // Every device is signed out now, not when its token happens to expire.
        attempt("DELETE FROM auth_sessions WHERE user_id = ?", userId);
        attempt("DELETE FROM sessions WHERE user_id = ?", userId);
        // An open top-up request would otherwise sit in the owner's queue forever.
        attempt("UPDATE wallet_topups SET status = 'REJECTED', "
                + "admin_note = 'Account deleted' WHERE user_id = ? AND status = 'PENDING'", userId);

        Integer stillThere = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NOT NULL",
                Integer.class, userId);
        return Map.of("deleted", true, "id", userId,
                "historyKept", true,
                "accountRetired", stillThere != null && stillThere > 0);
    }

    /** A dependent table this deployment does not have must not block the delete. */
    private void attempt(String sql, Object arg) {
        try {
            jdbc.update(sql, arg);
        } catch (RuntimeException ignored) {
            // No such table or column here.
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        Integer customers = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE space = 'CUSTOMER' AND deleted_at IS NULL", Integer.class);
        Integer active = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE space = 'CUSTOMER' AND account_status = 'ACTIVE' AND deleted_at IS NULL", Integer.class);
        BigDecimal balances = jdbc.queryForObject(
                "SELECT COALESCE(SUM(w.balance), 0) FROM users u JOIN wallet_accounts w ON w.user_id = u.id "
                        + "WHERE u.space = 'CUSTOMER' AND u.deleted_at IS NULL", BigDecimal.class);
        BigDecimal gift = jdbc.queryForObject(
                "SELECT COALESCE(SUM(w.gift_balance), 0) FROM users u JOIN wallet_accounts w ON w.user_id = u.id "
                        + "WHERE u.space = 'CUSTOMER' AND u.deleted_at IS NULL", BigDecimal.class);
        BigDecimal spent = jdbc.queryForObject(
                "SELECT COALESCE(-SUM(e.amount), 0) FROM users u JOIN wallet_entries e ON e.user_id = u.id "
                        + "WHERE u.space = 'CUSTOMER' AND u.deleted_at IS NULL AND e.amount < 0", BigDecimal.class);
        Long points = jdbc.queryForObject(
                "SELECT COALESCE(SUM(p.points), 0) FROM users u JOIN point_entries p ON p.user_id = u.id "
                        + "WHERE u.space = 'CUSTOMER' AND u.deleted_at IS NULL", Long.class);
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

    /** Deletes several accounts: the same rule for each, and a line for every one either way. */
    @Transactional
    public List<CustomerDeletion> deleteAll(long actorId, List<Long> ids) {
        access.requireSuperAdmin(actorId);
        List<CustomerDeletion> results = new java.util.ArrayList<>();
        for (Long id : ids == null ? List.<Long>of() : ids) {
            String name = jdbc.query("SELECT full_name FROM users WHERE id = ?",
                    (rs, i) -> rs.getString(1), id).stream().findFirst().orElse("Customer " + id);
            try {
                delete(actorId, id);
                results.add(new CustomerDeletion(id, name, null));
            } catch (ApiException refused) {
                results.add(new CustomerDeletion(id, name, refused.getMessage()));
            }
        }
        return results;
    }

    /**
     * Why an account cannot be deleted yet: money or an open booking still attached to it.
     * The history itself is never a reason, because deleting keeps it.
     */
    List<String> blockers(long userId) {
        List<String> found = new java.util.ArrayList<>();
        Integer rentals = jdbc.queryForObject(
                "SELECT COUNT(*) FROM rentals WHERE user_id = ? AND status = 'ACTIVE'",
                Integer.class, userId);
        if (rentals != null && rentals > 0) found.add(rentals + " active rental(s)");
        Integer holds = jdbc.queryForObject(
                "SELECT COUNT(*) FROM reservations WHERE user_id = ? AND status IN ('PENDING','ACTIVE')",
                Integer.class, userId);
        if (holds != null && holds > 0) found.add(holds + " open reservation(s)");
        Integer returns = jdbc.queryForObject(
                "SELECT COUNT(*) FROM returns r JOIN rentals t ON t.id = r.rental_id "
                        + "WHERE t.user_id = ? AND r.status IN "
                        + "('AWAITING_PHOTOS','PENDING_REVIEW','REQUIRES_MANUAL_REVIEW')",
                Integer.class, userId);
        if (returns != null && returns > 0) found.add(returns + " return(s) waiting for review");
        java.math.BigDecimal money = jdbc.queryForObject(
                "SELECT COALESCE(balance, 0) + COALESCE(gift_balance, 0) FROM wallet_accounts WHERE user_id = ?",
                java.math.BigDecimal.class, userId);
        if (money != null && money.signum() > 0) {
            found.add("EGP " + money.toPlainString() + " still in the wallet");
        }
        return found;
    }

    /** What one delete did, or why it was skipped. */
    public record CustomerDeletion(Long id, String name, String skippedBecause) {}
}
