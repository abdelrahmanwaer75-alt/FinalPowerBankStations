package com.powerbank.service;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * The wallet's vocabulary and its front door.
 *
 * The behaviour lives in three classes with one job each: {@link WalletLedger} for
 * the balance and its entries, {@link TopUpDesk} for the requests an administrator
 * decides, {@link WalletSettlement} for what a rental owes and gets back. This class
 * keeps the movement kinds, the two records the rest of the code passes around, the
 * shared arithmetic, and forwards each call to the class that owns it.
 */
@Service
public class WalletService implements IWalletService {

    public static final String TOPUP = "TOPUP";
    public static final String RESERVATION_FEE = "RESERVATION_FEE";
    public static final String RENTAL_PREPAID = "RENTAL_PREPAID";
    public static final String RENTAL_SETTLEMENT = "RENTAL_SETTLEMENT";
    public static final String LATE_FEE = "LATE_FEE";
    public static final String REFUND = "REFUND";
    public static final String ADMIN_ADJUST = "ADMIN_ADJUST";
    /** Gift balance: money earned from points, spent before the paid balance. */
    public static final String GIFT_EARNED = "GIFT_EARNED";
    public static final String GIFT_SPENT = "GIFT_SPENT";

    private final IWalletLedger ledger;
    private final ITopUpDesk topUps;
    private final IWalletSettlement settlement;

    public WalletService(IWalletLedger ledger, ITopUpDesk topUps, IWalletSettlement settlement) {
        this.ledger = ledger;
        this.topUps = topUps;
        this.settlement = settlement;
    }

    @Override
    public BigDecimal balance(long userId) {
        return ledger.balance(userId);
    }

    @Override
    public BigDecimal giftBalance(long userId) {
        return ledger.giftBalance(userId);
    }

    @Override
    public BigDecimal totalBalance(long userId) {
        return ledger.totalBalance(userId);
    }

    @Override
    public BigDecimal creditGiftForPoints(long userId, int points, String reason) {
        return ledger.creditGiftForPoints(userId, points, reason);
    }

    @Override
    public BigDecimal debit(long userId, BigDecimal amount, String kind, Long rentalId, Long reservationId,
                            Long topUpId, String note, Long createdBy) {
        return ledger.debit(userId, amount, kind, rentalId, reservationId, topUpId, note, createdBy);
    }

    @Override
    public BigDecimal credit(long userId, BigDecimal amount, String kind, Long rentalId, Long reservationId,
                             Long topUpId, String note, Long createdBy) {
        return ledger.credit(userId, amount, kind, rentalId, reservationId, topUpId, note, createdBy);
    }

    @Override
    public List<Entry> entries(long userId, int limit) {
        return ledger.entries(userId, limit);
    }

    @Override
    public TopUp requestTopUp(long userId, BigDecimal amount, String method, String reference, String note) {
        return topUps.requestTopUp(userId, amount, method, reference, note);
    }

    @Override
    public List<TopUp> topUpsOf(long userId) {
        return topUps.topUpsOf(userId);
    }

    @Override
    public List<TopUp> topUpsByStatus(String status) {
        return topUps.topUpsByStatus(status);
    }

    @Override
    public List<Map<String, Object>> recentTopUps(int limit) {
        return topUps.recentTopUps(limit);
    }

    @Override
    public TopUp topUpOf(long userId, long id) {
        return topUps.topUpOf(userId, id);
    }

    @Override
    public TopUp topUp(long id) {
        return topUps.topUp(id);
    }

    @Override
    public TopUp decideTopUp(long adminId, long id, boolean approve, String adminNote) {
        return topUps.decideTopUp(adminId, id, approve, adminNote);
    }

    @Override
    public BigDecimal adjust(long adminId, long userId, BigDecimal amount, String note) {
        return topUps.adjust(adminId, userId, amount, note);
    }

    @Override
    public BigDecimal outstanding(long userId) {
        return settlement.outstanding(userId);
    }

    @Override
    public BigDecimal chargeUpTo(long userId, BigDecimal amount, String kind, Long rentalId, String note) {
        return settlement.chargeUpTo(userId, amount, kind, rentalId, note);
    }

    @Override
    public void refundReservationFee(long userId, long reservationId) {
        settlement.refundReservationFee(userId, reservationId);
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

    public static String trim(String value, int max) {
        if (value == null) return null;
        String text = value.trim();
        return text.length() > max ? text.substring(0, max) : text;
    }

    public static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    public static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp stamp = rs.getTimestamp(column);
        return stamp == null ? null : stamp.toInstant();
    }

    public record Entry(long id, String kind, BigDecimal amount, BigDecimal balanceAfter, String note,
                        Long rentalId, Long reservationId, Instant at) {}

    public record TopUp(long id, long userId, BigDecimal amount, String method, String reference, String note,
                        String status, String adminNote, Instant createdAt, Instant decidedAt) {}
}
