package com.powerbank.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * What a rental still owes the wallet and what the wallet gives back: charging up
 * to the balance, and returning a reservation fee exactly once.
 */
@Service
@Transactional
public class WalletSettlement implements IWalletSettlement {

    private final JdbcTemplate jdbc;
    private final IWalletLedger ledger;

    public WalletSettlement(JdbcTemplate jdbc, IWalletLedger ledger) {
        this.jdbc = jdbc;
        this.ledger = ledger;
    }

    /** Takes what the balance can cover and returns it; the caller keeps the rest as owed. */
    @Override
    public BigDecimal chargeUpTo(long userId, BigDecimal amount, String kind, Long rentalId, String note) {
        BigDecimal value = WalletService.money(amount);
        if (value.signum() <= 0) return WalletService.money(BigDecimal.ZERO);
        BigDecimal available = ledger.balance(userId);
        BigDecimal take = value.min(available);
        if (take.signum() > 0) {
            ledger.debit(userId, take, kind, rentalId, null, null, note, null);
        }
        return take;
    }


    /** What the customer still owes from an earlier late fee, if anything. */
    @Override
    @Transactional(readOnly = true)
    public BigDecimal outstanding(long userId) {
        BigDecimal sum = jdbc.queryForObject(
                "SELECT COALESCE(SUM(outstanding_amount), 0) FROM rentals WHERE user_id = ? AND outstanding_amount > 0",
                BigDecimal.class, userId);
        return WalletService.money(sum);
    }

    /**
     * A hold that expired or was cancelled before pickup gives the reserve fee back,
     * once: the ledger is the record of whether it was taken and whether it was returned.
     */
    @Override
    public void refundReservationFee(long userId, long reservationId) {
        Integer taken = jdbc.queryForObject(
                "SELECT COUNT(*) FROM wallet_entries WHERE user_id = ? AND kind = ? AND reservation_id = ?",
                Integer.class, userId, WalletService.RESERVATION_FEE, reservationId);
        if (taken == null || taken == 0) return;
        Integer returned = jdbc.queryForObject(
                "SELECT COUNT(*) FROM wallet_entries WHERE user_id = ? AND kind = ? AND reservation_id = ?",
                Integer.class, userId, WalletService.REFUND, reservationId);
        if (returned != null && returned > 0) return;
        BigDecimal amount = jdbc.queryForObject(
                "SELECT -amount FROM wallet_entries WHERE user_id = ? AND kind = ? AND reservation_id = ? "
                        + "ORDER BY id DESC LIMIT 1",
                BigDecimal.class, userId, WalletService.RESERVATION_FEE, reservationId);
        if (amount == null || amount.signum() <= 0) return;
        ledger.credit(userId, amount, WalletService.REFUND, null, reservationId, null,
                "Reservation fee returned", null);
    }
}
