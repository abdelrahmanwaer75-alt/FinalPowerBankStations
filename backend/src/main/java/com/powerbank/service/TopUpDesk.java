package com.powerbank.service;

import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * The top-up requests a customer files and an administrator approves or rejects,
 * and the one place in this workflow where money moves: on approval, through the
 * ledger, once.
 */
@Service
@Transactional
public class TopUpDesk implements ITopUpDesk {

    private final JdbcTemplate jdbc;
    private final IWalletSettings settings;
    private final IWalletLedger ledger;
    private final INotificationService notifications;

    public TopUpDesk(JdbcTemplate jdbc, IWalletSettings settings, IWalletLedger ledger,
                     INotificationService notifications) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.ledger = ledger;
        this.notifications = notifications;
    }

    /** What a top-up costs the customer right now: the amount, checked against the limits. */
    @Override
    public WalletService.TopUp requestTopUp(long userId, BigDecimal amount, String method, String reference, String note) {
        WalletSettings.Settings s = settings.current();
        BigDecimal value = WalletService.money(amount);
        if (value.compareTo(s.minTopUp()) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOPUP_TOO_SMALL",
                    "The smallest top-up is EGP " + s.minTopUp().toPlainString() + ". Enter that or more.");
        }
        if (value.compareTo(s.maxTopUp()) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOPUP_TOO_LARGE",
                    "The largest top-up is EGP " + s.maxTopUp().toPlainString() + ". Enter that or less.");
        }
        String cleaned = method == null || method.isBlank() ? "OTHER" : method.trim().toUpperCase();
        // The same request twice is one request. A customer who taps twice, or a form
        // that submits twice, must not put two identical rows in the queue and leave a
        // person to reject one of them by hand. An identical request already waiting is
        // answered by the request that is already there.
        Integer waiting = jdbc.queryForObject(
                "SELECT COUNT(*) FROM wallet_topups WHERE user_id = ? AND amount = ? AND status = 'PENDING'",
                Integer.class, userId, value);
        if (waiting != null && waiting > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "TOPUP_ALREADY_WAITING",
                    "You already have a top-up of EGP " + value.toPlainString()
                            + " waiting for approval. It is answered before another one is needed.");
        }
        jdbc.update("INSERT INTO wallet_topups (user_id, amount, method, reference, note) VALUES (?, ?, ?, ?, ?)",
                userId, value, cleaned, WalletService.trim(reference, 120), WalletService.trim(note, 300));
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        return topUp(id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WalletService.TopUp> topUpsOf(long userId) {
        return jdbc.query("SELECT * FROM wallet_topups WHERE user_id = ? ORDER BY id DESC LIMIT 50",
                (rs, i) -> mapTopUp(rs), userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WalletService.TopUp> topUpsByStatus(String status) {
        return jdbc.query("SELECT * FROM wallet_topups WHERE status = ? ORDER BY id ASC LIMIT 200",
                (rs, i) -> mapTopUp(rs), status);
    }

    /** The whole top-up log for the console: every request, newest first, with the customer on it. */
    @Override
    @Transactional(readOnly = true)
    public List<java.util.Map<String, Object>> recentTopUps(int limit) {
        return jdbc.query("SELECT t.id, t.user_id, t.amount, t.method, t.reference, t.note, t.status, "
                        + "t.admin_note, t.created_at, t.decided_at, t.receipt_at, u.full_name, u.email, u.phone "
                        + "FROM wallet_topups t LEFT JOIN users u ON u.id = t.user_id "
                        + "ORDER BY t.id DESC LIMIT ?",
                (rs, i) -> {
                    java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("userId", rs.getLong("user_id"));
                    row.put("amount", rs.getBigDecimal("amount"));
                    row.put("method", rs.getString("method"));
                    row.put("reference", rs.getString("reference"));
                    row.put("note", rs.getString("note"));
                    row.put("status", rs.getString("status"));
                    row.put("adminNote", rs.getString("admin_note"));
                    row.put("createdAt", String.valueOf(rs.getTimestamp("created_at")));
                    row.put("decidedAt", rs.getTimestamp("decided_at") == null
                            ? null : String.valueOf(rs.getTimestamp("decided_at")));
                    row.put("customerName", rs.getString("full_name"));
                    row.put("customerEmail", rs.getString("email"));
                    row.put("customerPhone", rs.getString("phone"));
                    row.put("hasReceipt", rs.getTimestamp("receipt_at") != null);
                    return row;
                },
                Math.max(1, Math.min(limit, 300)));
    }

    /** One request, but only if it belongs to this customer. */
    @Override
    @Transactional(readOnly = true)
    public WalletService.TopUp topUpOf(long userId, long id) {
        WalletService.TopUp found = topUp(id);
        if (found.userId() != userId) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TOPUP_NOT_FOUND", "Top-up request not found");
        }
        return found;
    }

    @Override
    @Transactional(readOnly = true)
    public WalletService.TopUp topUp(long id) {
        List<WalletService.TopUp> rows = jdbc.query("SELECT * FROM wallet_topups WHERE id = ?", (rs, i) -> mapTopUp(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TOPUP_NOT_FOUND", "Top-up request not found");
        }
        return rows.get(0);
    }

    /**
     * Approving is the only thing that moves money here; rejecting just closes the
     * request. Both are idempotent, so a double click cannot credit twice.
     */
    @Override
    public WalletService.TopUp decideTopUp(long adminId, long id, boolean approve, String adminNote) {
        WalletService.TopUp request = topUp(id);
        if (!"PENDING".equals(request.status())) {
            return request;
        }
        String status = approve ? "APPROVED" : "REJECTED";
        int changed = jdbc.update("UPDATE wallet_topups SET status = ?, admin_note = ?, decided_by = ?, "
                        + "decided_at = CURRENT_TIMESTAMP WHERE id = ? AND status = 'PENDING'",
                status, WalletService.trim(adminNote, 300), adminId, id);
        if (changed > 0 && approve) {
            ledger.credit(request.userId(), request.amount(), WalletService.TOPUP, null, null, id,
                    "Top-up approved", adminId);
        }
        if (changed > 0) {
            // The customer hears the answer either way, not only when the money lands.
            String note = WalletService.trim(adminNote, 300);
            notifications.notifyInApp(request.userId(),
                    approve ? "Top-up approved" : "Top-up rejected",
                    approve
                            ? WalletService.money(request.amount()).toPlainString() + " EGP was added to your balance."
                            : WalletService.money(request.amount()).toPlainString()
                                    + " EGP was not added to your balance."
                                    + (note == null ? "" : " Reason: " + note));
        }
        return topUp(id);
    }

    /** An administrator adding or removing balance by hand, with a reason. */
    @Override
    public BigDecimal adjust(long adminId, long userId, BigDecimal amount, String note) {
        BigDecimal value = WalletService.money(amount);
        if (value.signum() == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT",
                    "Enter the amount you want to top up, in EGP.");
        }
        if (value.signum() > 0) {
            return ledger.credit(userId, value, WalletService.ADMIN_ADJUST, null, null, null,
                    WalletService.trim(note, 200), adminId);
        }
        return ledger.debit(userId, value.negate(), WalletService.ADMIN_ADJUST, null, null, null,
                WalletService.trim(note, 200), adminId);
    }


    private WalletService.TopUp mapTopUp(ResultSet rs) throws SQLException {
        return new WalletService.TopUp(rs.getLong("id"), rs.getLong("user_id"),
                WalletService.money(rs.getBigDecimal("amount")),
                rs.getString("method"), rs.getString("reference"), rs.getString("note"), rs.getString("status"),
                rs.getString("admin_note"), WalletService.instant(rs, "created_at"),
                WalletService.instant(rs, "decided_at"));
    }
}
