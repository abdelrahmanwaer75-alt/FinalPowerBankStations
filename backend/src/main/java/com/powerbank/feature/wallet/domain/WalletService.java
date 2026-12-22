package com.powerbank.feature.wallet.domain;

import com.powerbank.feature.notification.domain.NotificationPort;
import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import com.powerbank.feature.reservation.data.Reservation;

/**
 * The customer's balance and every movement on it.
 *
 * Money only moves through {@link #debit} and {@link #credit}, both of which
 * lock the account row, write a ledger entry and leave the balance and the entry
 * agreeing with each other. A rental or a top-up never touches the balance
 * directly, so the history can always explain the total.
 */
@Service
@Transactional
public class WalletService {

    public static final String TOPUP = "TOPUP";
    public static final String RESERVATION_FEE = "RESERVATION_FEE";
    public static final String RENTAL_PREPAID = "RENTAL_PREPAID";
    public static final String RENTAL_SETTLEMENT = "RENTAL_SETTLEMENT";
    public static final String LATE_FEE = "LATE_FEE";
    public static final String DAMAGE = "DAMAGE";
    public static final String REFUND = "REFUND";
    public static final String ADMIN_ADJUST = "ADMIN_ADJUST";
    public static final String CANCELLATION = "CANCELLATION";
    public static final String REVERSAL = "REVERSAL";
    /** Gift balance: money earned from points, spent before the paid balance. */
    public static final String GIFT_EARNED = "GIFT_EARNED";
    public static final String GIFT_SPENT = "GIFT_SPENT";
    public static final String GIFT_REFUND = "GIFT_REFUND";
    /** The customer turned points into gift balance by hand. */
    public static final String POINTS_REDEEMED = "POINTS_REDEEMED";

    private final JdbcTemplate jdbc;
    private final WalletSettings settings;
    private final NotificationPort notifications;

    public WalletService(JdbcTemplate jdbc, WalletSettings settings, NotificationPort notifications) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.notifications = notifications;
    }

    /** Creates the account on first use, so a customer who never topped up still has one. */
    void ensureAccount(long userId) {
        jdbc.update("INSERT IGNORE INTO wallet_accounts (user_id, balance) VALUES (?, 0.00)", userId);
    }

    @Transactional(readOnly = true)
    public BigDecimal balance(long userId) {
        List<BigDecimal> rows = jdbc.queryForList(
                "SELECT balance FROM wallet_accounts WHERE user_id = ?", BigDecimal.class, userId);
        return rows.isEmpty() ? money(BigDecimal.ZERO) : money(rows.get(0));
    }

    /** The part of the balance that came from points. */
    @Transactional(readOnly = true)
    public BigDecimal giftBalance(long userId) {
        List<BigDecimal> rows = jdbc.queryForList(
                "SELECT gift_balance FROM wallet_accounts WHERE user_id = ?", BigDecimal.class, userId);
        return rows.isEmpty() ? money(BigDecimal.ZERO) : money(rows.get(0));
    }

    /** Everything the customer can spend: the paid balance plus the gift balance. */
    @Transactional(readOnly = true)
    public BigDecimal totalBalance(long userId) {
        return money(balance(userId).add(giftBalance(userId)));
    }

    /** Points become gift balance at the rate the owner sets. */
    public BigDecimal creditGiftForPoints(long userId, int points, String reason) {
        if (points <= 0) return BigDecimal.ZERO;
        BigDecimal perPoint = settings.current().giftPerPoint();
        BigDecimal amount = money(perPoint.multiply(BigDecimal.valueOf(points)));
        if (amount.signum() <= 0) return BigDecimal.ZERO;
        ensureAccount(userId);
        lockBoth(userId);
        jdbc.update("UPDATE wallet_accounts SET gift_balance = gift_balance + ? WHERE user_id = ?", amount, userId);
        BigDecimal gift = giftBalance(userId);
        jdbc.update("INSERT INTO wallet_entries (user_id, kind, amount, balance_after, rental_id, reservation_id, "
                        + "topup_id, note, created_by) VALUES (?, ?, ?, ?, NULL, NULL, NULL, ?, NULL)",
                userId, GIFT_EARNED, amount, balance(userId),
                points + " points from " + reason.toLowerCase().replace('_', ' ') + " became gift balance");
        return gift;
    }

    /** The rate in force for one point, so the points page and the server agree on the value. */
    @Transactional(readOnly = true)
    public BigDecimal giftPerPoint() {
        BigDecimal perPoint = settings.current().giftPerPoint();
        return perPoint == null ? BigDecimal.ZERO : perPoint;
    }

    /**
     * Points the customer redeemed by hand become gift balance. The points are taken off their
     * total by the caller in the same transaction, so this only moves the money.
     */
    public BigDecimal creditPointsRedemption(long userId, int points) {
        BigDecimal amount = money(giftPerPoint().multiply(BigDecimal.valueOf(points)));
        if (amount.signum() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT",
                    "These points are not worth anything at the current rate.");
        }
        ensureAccount(userId);
        lockBoth(userId);
        jdbc.update("UPDATE wallet_accounts SET gift_balance = gift_balance + ? WHERE user_id = ?",
                amount, userId);
        jdbc.update("INSERT INTO wallet_entries (user_id, kind, amount, balance_after, rental_id, reservation_id, "
                        + "topup_id, note, created_by) VALUES (?, ?, ?, ?, NULL, NULL, NULL, ?, NULL)",
                userId, POINTS_REDEEMED, amount, balance(userId),
                points + " points redeemed into gift balance");
        return amount;
    }

    /** Takes money out. Gift balance goes first, then the paid balance. Refuses when neither covers it. */
    public BigDecimal debit(long userId, BigDecimal amount, String kind, Long rentalId, Long reservationId,
                            Long topUpId, String note, Long createdBy) {
        BigDecimal value = money(amount);
        if (value.signum() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT",
                    "Enter an amount in EGP greater than zero.");
        }
        ensureAccount(userId);
        BigDecimal[] held = lockBoth(userId);
        BigDecimal paid = held[0];
        BigDecimal gift = held[1];
        if (paid.add(gift).compareTo(value) < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_BALANCE",
                    "Your wallet balance is EGP " + paid.add(gift).toPlainString() + " and this costs EGP "
                            + value.toPlainString() + ". Top up EGP "
                            + value.subtract(paid.add(gift)).toPlainString() + " and try again.");
        }
        BigDecimal fromGift = gift.min(value);
        BigDecimal fromPaid = value.subtract(fromGift);
        if (fromGift.signum() > 0) {
            jdbc.update("UPDATE wallet_accounts SET gift_balance = gift_balance - ? WHERE user_id = ?",
                    fromGift, userId);
            jdbc.update("INSERT INTO wallet_entries (user_id, kind, amount, balance_after, rental_id, reservation_id, "
                            + "topup_id, note, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    userId, GIFT_SPENT, fromGift.negate(), paid, rentalId, reservationId, topUpId,
                    note == null || note.isBlank() ? "Paid from gift balance" : note + " (from gift balance)",
                    createdBy);
        }
        if (fromPaid.signum() > 0) {
            return write(userId, fromPaid.negate(), kind, rentalId, reservationId, topUpId, note, createdBy);
        }
        return paid;
    }

    /**
     * Takes money out even when the wallet cannot cover it, leaving the paid balance negative.
     * Only a decision a person made on purpose uses this: the rejection fee a member of staff
     * typed. Everything else keeps the rule that a balance never goes below zero on its own.
     */
    public BigDecimal chargeBelowZero(long userId, BigDecimal amount, String kind, Long rentalId,
                                      String note, Long createdBy) {
        BigDecimal value = money(amount);
        if (value.signum() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT",
                    "Enter an amount in EGP greater than zero.");
        }
        ensureAccount(userId);
        BigDecimal[] held = lockBoth(userId);
        BigDecimal paid = held[0];
        BigDecimal gift = held[1];
        BigDecimal fromGift = gift.min(value);
        BigDecimal fromPaid = value.subtract(fromGift);
        if (fromGift.signum() > 0) {
            jdbc.update("UPDATE wallet_accounts SET gift_balance = gift_balance - ? WHERE user_id = ?",
                    fromGift, userId);
            jdbc.update("INSERT INTO wallet_entries (user_id, kind, amount, balance_after, rental_id, reservation_id, "
                            + "topup_id, note, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    userId, GIFT_SPENT, fromGift.negate(), paid, rentalId, null, null,
                    note == null || note.isBlank() ? "Paid from gift balance" : note + " (from gift balance)",
                    createdBy);
        }
        BigDecimal after = money(lockBalance(userId).subtract(fromPaid));
        jdbc.update("UPDATE wallet_accounts SET balance = ? WHERE user_id = ?", after, userId);
        jdbc.update("INSERT INTO wallet_entries (user_id, kind, amount, balance_after, rental_id, reservation_id, "
                        + "topup_id, note, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                userId, kind, fromPaid.negate(), after, rentalId, null, null, note, createdBy);
        return after;
    }

    /** The paid balance and the gift balance, locked together so a payment cannot race another. */
    private BigDecimal[] lockBoth(long userId) {
        return jdbc.query("SELECT balance, gift_balance FROM wallet_accounts WHERE user_id = ? FOR UPDATE",
                rs -> rs.next()
                        ? new BigDecimal[]{money(rs.getBigDecimal("balance")), money(rs.getBigDecimal("gift_balance"))}
                        : new BigDecimal[]{money(BigDecimal.ZERO), money(BigDecimal.ZERO)},
                userId);
    }

    public BigDecimal credit(long userId, BigDecimal amount, String kind, Long rentalId, Long reservationId,
                             Long topUpId, String note, Long createdBy) {
        BigDecimal value = money(amount);
        if (value.signum() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT",
                    "Enter an amount in EGP greater than zero.");
        }
        ensureAccount(userId);
        BigDecimal current = lockBalance(userId);
        return write(userId, value, kind, rentalId, reservationId, topUpId, note, createdBy);
    }

    /** The balance after the movement; the caller usually shows it straight back. */
    private BigDecimal write(long userId, BigDecimal delta, String kind, Long rentalId, Long reservationId,
                             Long topUpId, String note, Long createdBy) {
        BigDecimal after = lockBalance(userId).add(delta);
        if (after.signum() < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_BALANCE",
                    "Your balance is not enough for this.");
        }
        BigDecimal before = lockBalance(userId);
        jdbc.update("UPDATE wallet_accounts SET balance = ? WHERE user_id = ?", after, userId);
        // One notice as the balance falls below the price of an hour, not one per deduction.
        BigDecimal hourPrice = settings.current().hourlyPrice();
        if (delta.signum() < 0 && before.compareTo(hourPrice) >= 0 && after.compareTo(hourPrice) < 0) {
            try {
                notifications.notifyInApp(userId, "رصيدك قرّب يخلص",
                        "فاضل في محفظتك " + after.toPlainString() + " جنيه، أقل من تمن ساعة. اشحن قبل الإيجار الجاي.");
            } catch (RuntimeException ignored) {
                // A missing notice must never fail the payment.
            }
        }
        jdbc.update("INSERT INTO wallet_entries (user_id, kind, amount, balance_after, rental_id, reservation_id, "
                        + "topup_id, note, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                userId, kind, money(delta), after, rentalId, reservationId, topUpId, note, createdBy);
        return after;
    }

    private BigDecimal lockBalance(long userId) {
        List<BigDecimal> rows = jdbc.queryForList(
                "SELECT balance FROM wallet_accounts WHERE user_id = ? FOR UPDATE", BigDecimal.class, userId);
        return rows.isEmpty() ? money(BigDecimal.ZERO) : money(rows.get(0));
    }

    @Transactional(readOnly = true)
    public List<Entry> entries(long userId, int limit) {
        return jdbc.query("SELECT id, kind, amount, balance_after, note, rental_id, reservation_id, "
                        + "created_by, reversal_of_entry_id, created_at "
                        + "FROM wallet_entries WHERE user_id = ? ORDER BY id DESC LIMIT ?",
                (rs, i) -> new Entry(rs.getLong("id"), rs.getString("kind"), money(rs.getBigDecimal("amount")),
                        money(rs.getBigDecimal("balance_after")), rs.getString("note"),
                        nullableLong(rs, "rental_id"), nullableLong(rs, "reservation_id"),
                        nullableLong(rs, "created_by"), nullableLong(rs, "reversal_of_entry_id"),
                        instant(rs, "created_at")),
                userId, Math.max(1, Math.min(limit, 100)));
    }

    /** What a top-up costs the customer right now: the amount, checked against the limits. */
    public TopUp requestTopUp(long userId, BigDecimal amount, String method, String reference, String note) {
        WalletSettings.Settings s = settings.current();
        BigDecimal value = money(amount);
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
        // person to reject one of them by hand.
        Integer waiting = jdbc.queryForObject(
                "SELECT COUNT(*) FROM wallet_topups WHERE user_id = ? AND amount = ? AND status = 'PENDING'",
                Integer.class, userId, value);
        if (waiting != null && waiting > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "TOPUP_ALREADY_WAITING",
                    "You already have a top-up of EGP " + value.toPlainString()
                            + " waiting for approval. It is answered before another one is needed.");
        }
        jdbc.update("INSERT INTO wallet_topups (user_id, amount, method, reference, note) VALUES (?, ?, ?, ?, ?)",
                userId, value, cleaned, trim(reference, 120), trim(note, 300));
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        return topUp(id);
    }

    @Transactional(readOnly = true)
    public List<TopUp> topUpsOf(long userId) {
        return jdbc.query("SELECT * FROM wallet_topups WHERE user_id = ? ORDER BY id DESC LIMIT 50",
                (rs, i) -> mapTopUp(rs), userId);
    }

    /** Waiting requests for the console, with the customer on each row so it is not a bare id. */
    @Transactional(readOnly = true)
    public List<java.util.Map<String, Object>> topUpsByStatus(String status) {
        return jdbc.query("SELECT t.id, t.user_id, t.amount, t.method, t.reference, t.note, t.status, "
                        + "t.admin_note, t.created_at, t.decided_at, t.receipt_at, u.full_name, u.email, u.phone "
                        + "FROM wallet_topups t LEFT JOIN users u ON u.id = t.user_id "
                        + "WHERE t.status = ? ORDER BY t.id ASC LIMIT 200",
                (rs, i) -> topUpRow(rs), status);
    }

    /** The whole top-up log for the console: every request, newest first, with the customer on it. */
    @Transactional(readOnly = true)
    public List<java.util.Map<String, Object>> recentTopUps(int limit) {
        return jdbc.query("SELECT t.id, t.user_id, t.amount, t.method, t.reference, t.note, t.status, "
                        + "t.admin_note, t.created_at, t.decided_at, t.receipt_at, u.full_name, u.email, u.phone "
                        + "FROM wallet_topups t LEFT JOIN users u ON u.id = t.user_id "
                        + "ORDER BY t.id DESC LIMIT ?",
                (rs, i) -> topUpRow(rs),
                Math.max(1, Math.min(limit, 300)));
    }

    /** One request, but only if it belongs to this customer. */
    @Transactional(readOnly = true)
    public TopUp topUpOf(long userId, long id) {
        TopUp found = topUp(id);
        if (found.userId() != userId) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TOPUP_NOT_FOUND", "Top-up request not found");
        }
        return found;
    }

    @Transactional(readOnly = true)
    public TopUp topUp(long id) {
        List<TopUp> rows = jdbc.query("SELECT * FROM wallet_topups WHERE id = ?", (rs, i) -> mapTopUp(rs), id);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TOPUP_NOT_FOUND", "Top-up request not found");
        }
        return rows.get(0);
    }

    /**
     * Approving is the only thing that moves money here; rejecting just closes the
     * request. Both are idempotent, so a double click cannot credit twice.
     */
    public TopUp decideTopUp(long adminId, long id, boolean approve, String adminNote) {
        TopUp request = topUp(id);
        if (!"PENDING".equals(request.status())) {
            return request;
        }
        String status = approve ? "APPROVED" : "REJECTED";
        int changed = jdbc.update("UPDATE wallet_topups SET status = ?, admin_note = ?, decided_by = ?, "
                        + "decided_at = CURRENT_TIMESTAMP WHERE id = ? AND status = 'PENDING'",
                status, trim(adminNote, 300), adminId, id);
        if (changed > 0 && approve) {
            credit(request.userId(), request.amount(), TOPUP, null, null, id,
                    "Top-up approved", adminId);
        }
        if (changed > 0) {
            // The customer hears the answer either way, not only when the money lands.
            String note = trim(adminNote, 300);
            notifications.notifyInApp(request.userId(),
                    approve ? "Top-up approved" : "Top-up rejected",
                    approve
                            ? money(request.amount()).toPlainString() + " EGP was added to your balance."
                            : money(request.amount()).toPlainString()
                                    + " EGP was not added to your balance."
                                    + (note == null ? "" : " Reason: " + note));
        }
        return topUp(id);
    }

    /** An administrator adding or removing balance by hand, with a reason. */
    public BigDecimal adjust(long adminId, long userId, BigDecimal amount, String note) {
        BigDecimal value = money(amount);
        if (value.signum() == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT",
                    "Enter the amount you want to top up, in EGP.");
        }
        if (value.signum() > 0) {
            return credit(userId, value, ADMIN_ADJUST, null, null, null, trim(note, 200), adminId);
        }
        // Taking money out by hand may leave the balance negative: what cannot be
        // covered becomes money the customer owes, and the line says who took it.
        ensureAccount(userId);
        BigDecimal after = money(lockBalance(userId).subtract(value.negate()));
        jdbc.update("UPDATE wallet_accounts SET balance = ? WHERE user_id = ?", after, userId);
        jdbc.update("INSERT INTO wallet_entries (user_id, kind, amount, balance_after, rental_id, reservation_id, "
                        + "topup_id, note, created_by) VALUES (?, ?, ?, ?, NULL, NULL, NULL, ?, ?)",
                userId, ADMIN_ADJUST, value, after, trim(note, 200), adminId);
        return after;
    }

    /**
     * Undoes one ledger line by writing its opposite, linked to the line it undoes. The
     * original stays where it is: the history shows the mistake and the correction.
     */
    public BigDecimal reverseEntry(long adminId, long entryId, String reason) {
        String why = trim(reason, 180);
        if (why == null || why.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REASON_REQUIRED",
                    "Say why this entry is being reversed.");
        }
        var rows = jdbc.query("SELECT user_id, kind, amount FROM wallet_entries WHERE id = ?",
                (rs, i) -> new Object[] { rs.getLong("user_id"), rs.getString("kind"), rs.getBigDecimal("amount") },
                entryId);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "ENTRY_NOT_FOUND", "That ledger entry does not exist.");
        }
        long userId = (Long) rows.get(0)[0];
        String kind = (String) rows.get(0)[1];
        BigDecimal amount = money((BigDecimal) rows.get(0)[2]);
        if (REVERSAL.equals(kind)) {
            throw new ApiException(HttpStatus.CONFLICT, "CANNOT_REVERSE_REVERSAL",
                    "That entry is itself a reversal. Reverse the original instead.");
        }
        Integer already = jdbc.queryForObject(
                "SELECT COUNT(*) FROM wallet_entries WHERE reversal_of_entry_id = ?", Integer.class, entryId);
        if (already != null && already > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_REVERSED",
                    "That entry has already been reversed.");
        }
        BigDecimal opposite = amount.negate();
        ensureAccount(userId);
        // A correction can leave the balance negative: the customer then owes it.
        BigDecimal after = money(lockBalance(userId).add(opposite));
        jdbc.update("UPDATE wallet_accounts SET balance = ? WHERE user_id = ?", after, userId);
        jdbc.update("INSERT INTO wallet_entries (user_id, kind, amount, balance_after, rental_id, reservation_id, "
                        + "topup_id, note, created_by, reversal_of_entry_id) "
                        + "VALUES (?, ?, ?, ?, NULL, NULL, NULL, ?, ?, ?)",
                userId, REVERSAL, opposite, after, "Reversal of entry " + entryId + ": " + why, adminId, entryId);
        return after;
    }

    /** What the customer still owes from an earlier late fee, if anything. */
    @Transactional(readOnly = true)
    public BigDecimal outstanding(long userId) {
        BigDecimal sum = jdbc.queryForObject(
                "SELECT COALESCE(SUM(outstanding_amount), 0) FROM rentals WHERE user_id = ? AND outstanding_amount > 0",
                BigDecimal.class, userId);
        return money(sum);
    }

    /** Takes what the balance can cover and returns it; the caller keeps the rest as owed. */
    public BigDecimal chargeUpTo(long userId, BigDecimal amount, String kind, Long rentalId, String note) {
        BigDecimal value = money(amount);
        if (value.signum() <= 0) return money(BigDecimal.ZERO);
        BigDecimal available = balance(userId);
        BigDecimal take = value.min(available);
        if (take.signum() > 0) {
            debit(userId, take, kind, rentalId, null, null, note, null);
        }
        return take;
    }

    /**
     * A hold that expired or was cancelled before pickup gives the reserve fee back,
     * once: the ledger is the record of whether it was taken and whether it was returned.
     */
    public void refundReservationFee(long userId, long reservationId) {
        BigDecimal fromPaid = taken(userId, reservationId, RESERVATION_FEE);
        BigDecimal fromGift = taken(userId, reservationId, GIFT_SPENT);
        if (fromPaid.signum() <= 0 && fromGift.signum() <= 0) return;
        Integer returned = jdbc.queryForObject(
                "SELECT COUNT(*) FROM wallet_entries WHERE user_id = ? AND reservation_id = ? "
                        + "AND kind IN (?, ?)",
                Integer.class, userId, reservationId, REFUND, GIFT_REFUND);
        if (returned != null && returned > 0) return;
        // The fee is taken gift-first and then from the paid balance, so each part goes
        // back to the pot it came from. Paying back only the last row kept the gift part.
        if (fromGift.signum() > 0) {
            ensureAccount(userId);
            BigDecimal paid = lockBalance(userId);
            jdbc.update("UPDATE wallet_accounts SET gift_balance = gift_balance + ? WHERE user_id = ?",
                    fromGift, userId);
            jdbc.update("INSERT INTO wallet_entries (user_id, kind, amount, balance_after, rental_id, reservation_id, "
                            + "topup_id, note, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    userId, GIFT_REFUND, fromGift, paid, null, reservationId, null,
                    "Reservation fee returned to gift balance", null);
        }
        if (fromPaid.signum() > 0) {
            credit(userId, fromPaid, REFUND, null, reservationId, null, "Reservation fee returned", null);
        }
    }

    /**
     * Gives back money that was paid up front for a rental, split the way it was taken:
     * the gift part returns to the gift balance, the rest to the paid balance.
     */
    public BigDecimal refundPrepaid(long userId, long rentalId, BigDecimal amount, String note) {
        BigDecimal value = money(amount);
        if (value.signum() <= 0) return money(BigDecimal.ZERO);
        BigDecimal fromGift = takenForRental(userId, rentalId, GIFT_SPENT);
        BigDecimal fromPaid = takenForRental(userId, rentalId, RENTAL_PREPAID);
        BigDecimal paid = fromGift.add(fromPaid);
        // Never give back more than this rental actually took: the ledger is the record.
        if (paid.signum() <= 0) return money(BigDecimal.ZERO);
        if (value.compareTo(paid) > 0) value = paid;
        BigDecimal giftShare = money(value.multiply(fromGift).divide(paid, 4, RoundingMode.HALF_UP));
        if (giftShare.compareTo(value) > 0) giftShare = value;
        BigDecimal paidShare = money(value.subtract(giftShare));
        if (giftShare.signum() > 0) {
            ensureAccount(userId);
            BigDecimal balance = lockBalance(userId);
            jdbc.update("UPDATE wallet_accounts SET gift_balance = gift_balance + ? WHERE user_id = ?",
                    giftShare, userId);
            jdbc.update("INSERT INTO wallet_entries (user_id, kind, amount, balance_after, rental_id, reservation_id, "
                            + "topup_id, note, created_by) VALUES (?, ?, ?, ?, ?, NULL, NULL, ?, NULL)",
                    userId, GIFT_REFUND, giftShare, balance, rentalId, note + " (gift part)");
        }
        if (paidShare.signum() > 0) {
            credit(userId, paidShare, REFUND, rentalId, null, null, note, null);
        }
        return money(value);
    }

    /** How much of one ledger kind was taken for a single rental, as a positive amount. */
    private BigDecimal takenForRental(long userId, long rentalId, String kind) {
        BigDecimal sum = jdbc.queryForObject(
                "SELECT COALESCE(SUM(-amount), 0) FROM wallet_entries "
                        + "WHERE user_id = ? AND rental_id = ? AND kind = ?",
                BigDecimal.class, userId, rentalId, kind);
        return money(sum == null ? BigDecimal.ZERO : sum);
    }

    /** How much of one ledger kind was taken for a single reservation, as a positive amount. */
    private BigDecimal taken(long userId, long reservationId, String kind) {
        BigDecimal sum = jdbc.queryForObject(
                "SELECT COALESCE(SUM(-amount), 0) FROM wallet_entries "
                        + "WHERE user_id = ? AND reservation_id = ? AND kind = ?",
                BigDecimal.class, userId, reservationId, kind);
        return money(sum == null ? BigDecimal.ZERO : sum);
    }

    public static BigDecimal money(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : value.setScale(2, RoundingMode.HALF_UP);
    }

    /** Whole hours, rounded up: three hours and one minute is four hours' worth. */
    public static int billableHours(long minutes) {
        if (minutes <= 0) return 0;
        return (int) ((minutes + 59) / 60);
    }

    private static String trim(String value, int max) {
        if (value == null) return null;
        String text = value.trim();
        return text.length() > max ? text.substring(0, max) : text;
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        var stamp = rs.getTimestamp(column);
        return stamp == null ? null : stamp.toInstant();
    }

    /** One row of the console's top-up table: the request and who asked for it. */
    private java.util.Map<String, Object> topUpRow(ResultSet rs) throws SQLException {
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
    }

    private TopUp mapTopUp(ResultSet rs) throws SQLException {
        return new TopUp(rs.getLong("id"), rs.getLong("user_id"), money(rs.getBigDecimal("amount")),
                rs.getString("method"), rs.getString("reference"), rs.getString("note"), rs.getString("status"),
                rs.getString("admin_note"), instant(rs, "created_at"), instant(rs, "decided_at"));
    }

    public record Entry(long id, String kind, BigDecimal amount, BigDecimal balanceAfter, String note,
                        Long rentalId, Long reservationId, Long createdBy, Long reversalOfEntryId,
                        Instant at) {}

    public record TopUp(long id, long userId, BigDecimal amount, String method, String reference, String note,
                        String status, String adminNote, Instant createdAt, Instant decidedAt) {}
}
