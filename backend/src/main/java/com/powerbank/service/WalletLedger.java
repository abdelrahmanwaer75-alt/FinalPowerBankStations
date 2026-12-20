package com.powerbank.service;

import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/**
 * The balance and every movement on it.
 *
 * Money only moves through {@link #debit} and {@link #credit}, both of which lock
 * the account row, write a ledger entry and leave the balance and the entry
 * agreeing with each other. Top-ups and settlements reach the money only through
 * this class, so the history can always explain the total.
 */
@Service
@Transactional
public class WalletLedger implements IWalletLedger {

    private final JdbcTemplate jdbc;
    private final IWalletSettings settings;
    private final INotificationService notifications;

    public WalletLedger(JdbcTemplate jdbc, IWalletSettings settings, INotificationService notifications) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.notifications = notifications;
    }

    /** Creates the account on first use, so a customer who never topped up still has one. */
    @Override
    public void ensureAccount(long userId) {
        jdbc.update("INSERT IGNORE INTO wallet_accounts (user_id, balance) VALUES (?, 0.00)", userId);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal balance(long userId) {
        List<BigDecimal> rows = jdbc.queryForList(
                "SELECT balance FROM wallet_accounts WHERE user_id = ?", BigDecimal.class, userId);
        return rows.isEmpty() ? money(BigDecimal.ZERO) : money(rows.get(0));
    }

    /** The part of the balance that came from points. */
    @Override
    @Transactional(readOnly = true)
    public BigDecimal giftBalance(long userId) {
        List<BigDecimal> rows = jdbc.queryForList(
                "SELECT gift_balance FROM wallet_accounts WHERE user_id = ?", BigDecimal.class, userId);
        return rows.isEmpty() ? money(BigDecimal.ZERO) : money(rows.get(0));
    }

    /** Everything the customer can spend: the paid balance plus the gift balance. */
    @Override
    @Transactional(readOnly = true)
    public BigDecimal totalBalance(long userId) {
        return money(balance(userId).add(giftBalance(userId)));
    }

    /** Points become gift balance at the rate the owner sets. */
    @Override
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
                userId, WalletService.GIFT_EARNED, amount, balance(userId),
                points + " points from " + reason.toLowerCase().replace('_', ' ') + " became gift balance");
        return gift;
    }

    /** Takes money out. Gift balance goes first, then the paid balance. Refuses when neither covers it. */
    @Override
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
                    userId, WalletService.GIFT_SPENT, fromGift.negate(), paid, rentalId, reservationId, topUpId,
                    note == null || note.isBlank() ? "Paid from gift balance" : note + " (from gift balance)",
                    createdBy);
        }
        if (fromPaid.signum() > 0) {
            return write(userId, fromPaid.negate(), kind, rentalId, reservationId, topUpId, note, createdBy);
        }
        return paid;
    }

    /** The paid balance and the gift balance, locked together so a payment cannot race another. */
    private BigDecimal[] lockBoth(long userId) {
        return jdbc.query("SELECT balance, gift_balance FROM wallet_accounts WHERE user_id = ? FOR UPDATE",
                rs -> rs.next()
                        ? new BigDecimal[]{money(rs.getBigDecimal("balance")), money(rs.getBigDecimal("gift_balance"))}
                        : new BigDecimal[]{money(BigDecimal.ZERO), money(BigDecimal.ZERO)},
                userId);
    }

    @Override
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
                    "Your wallet balance is EGP " + after.abs().toPlainString()
                            + " short of what this needs. Top up in your wallet and try again.");
        }
        BigDecimal before = lockBalance(userId);
        jdbc.update("UPDATE wallet_accounts SET balance = ? WHERE user_id = ?", after, userId);
        // One notice as the balance falls below the price of an hour, not one per deduction.
        BigDecimal hourPrice = settings.current().hourlyPrice();
        if (delta.signum() < 0 && before.compareTo(hourPrice) >= 0 && after.compareTo(hourPrice) < 0) {
            try {
                notifications.notifyInApp(userId, "Your balance is running low",
                        "You have " + after.toPlainString() + " left, less than an hour costs. Top up before your next rental.");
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

    @Override
    @Transactional(readOnly = true)
    public List<WalletService.Entry> entries(long userId, int limit) {
        return jdbc.query("SELECT id, kind, amount, balance_after, note, rental_id, reservation_id, created_at "
                        + "FROM wallet_entries WHERE user_id = ? ORDER BY id DESC LIMIT ?",
                (rs, i) -> new WalletService.Entry(rs.getLong("id"), rs.getString("kind"), money(rs.getBigDecimal("amount")),
                        money(rs.getBigDecimal("balance_after")), rs.getString("note"),
                        WalletService.nullableLong(rs, "rental_id"), WalletService.nullableLong(rs, "reservation_id"),
                        WalletService.instant(rs, "created_at")),
                userId, Math.max(1, Math.min(limit, 100)));
    }

    static BigDecimal money(BigDecimal value) {
        return WalletService.money(value);
    }
}
