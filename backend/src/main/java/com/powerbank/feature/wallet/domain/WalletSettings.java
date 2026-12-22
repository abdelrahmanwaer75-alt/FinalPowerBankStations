package com.powerbank.feature.wallet.domain;

import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * The numbers the owner sets from the admin panel: what an hour costs, what a
 * reservation takes up front, the late fee, when the countdown turns red, the
 * hours a customer may buy, the top-up limits, and the balance someone needs
 * before they may reserve at all. None of these live in code.
 */
@Service
@Transactional
public class WalletSettings {

    private final JdbcTemplate jdbc;

    public WalletSettings(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Settings current() {
        List<Settings> rows = jdbc.query("SELECT hourly_price, reserve_fee, late_fee_per_hour, warn_minutes_before, "
                        + "min_hours, max_hours, min_topup, max_topup, min_balance_to_rent, gift_per_point, "
                        + "early_return_fee_percent, damage_fee, cancel_fee, cancel_grace_minutes, late_grace_minutes, "
                        + "extension_hour_price "
                        + "FROM wallet_settings WHERE id = 1",
                (rs, i) -> new Settings(
                        WalletService.money(rs.getBigDecimal("hourly_price")),
                        WalletService.money(rs.getBigDecimal("reserve_fee")),
                        WalletService.money(rs.getBigDecimal("late_fee_per_hour")),
                        rs.getInt("warn_minutes_before"),
                        rs.getInt("min_hours"),
                        rs.getInt("max_hours"),
                        WalletService.money(rs.getBigDecimal("min_topup")),
                        WalletService.money(rs.getBigDecimal("max_topup")),
                        WalletService.money(rs.getBigDecimal("min_balance_to_rent")),
                        rs.getBigDecimal("gift_per_point") == null
                                ? new BigDecimal("0.0500") : rs.getBigDecimal("gift_per_point"),
                        rs.getBigDecimal("early_return_fee_percent") == null
                                ? new BigDecimal("15.00") : rs.getBigDecimal("early_return_fee_percent"),
                        rs.getBigDecimal("damage_fee") == null
                                ? new BigDecimal("100.00") : rs.getBigDecimal("damage_fee"),
                        rs.getBigDecimal("cancel_fee") == null
                                ? BigDecimal.ZERO : WalletService.money(rs.getBigDecimal("cancel_fee")),
                        rs.getInt("cancel_grace_minutes"), rs.getInt("late_grace_minutes"),
                        rs.getBigDecimal("extension_hour_price") == null
                                ? WalletService.money(rs.getBigDecimal("hourly_price"))
                                : WalletService.money(rs.getBigDecimal("extension_hour_price"))));
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "WALLET_SETTINGS_MISSING",
                    "The wallet settings row is missing");
        }
        return rows.get(0);
    }

    public Settings update(BigDecimal hourlyPrice, BigDecimal reserveFee, BigDecimal lateFeePerHour,
                           Integer warnMinutesBefore, Integer minHours, Integer maxHours,
                           BigDecimal minTopUp, BigDecimal maxTopUp, BigDecimal minBalanceToRent,
                           BigDecimal giftPerPoint, BigDecimal earlyReturnFeePercent,
                           BigDecimal damageFee, BigDecimal cancelFee, Integer cancelGraceMinutes,
                           Integer lateGraceMinutes, BigDecimal extensionHourPrice) {
        Settings now = current();
        Settings next = new Settings(
                hourlyPrice == null ? now.hourlyPrice() : WalletService.money(hourlyPrice),
                reserveFee == null ? now.reserveFee() : WalletService.money(reserveFee),
                lateFeePerHour == null ? now.lateFeePerHour() : WalletService.money(lateFeePerHour),
                warnMinutesBefore == null ? now.warnMinutesBefore() : warnMinutesBefore,
                minHours == null ? now.minHours() : minHours,
                maxHours == null ? now.maxHours() : maxHours,
                minTopUp == null ? now.minTopUp() : WalletService.money(minTopUp),
                maxTopUp == null ? now.maxTopUp() : WalletService.money(maxTopUp),
                minBalanceToRent == null ? now.minBalanceToRent() : WalletService.money(minBalanceToRent),
                giftPerPoint == null ? now.giftPerPoint() : giftPerPoint,
                earlyReturnFeePercent == null ? now.earlyReturnFeePercent() : earlyReturnFeePercent,
                damageFee == null ? now.damageFee() : WalletService.money(damageFee),
                cancelFee == null ? now.cancelFee() : WalletService.money(cancelFee),
                cancelGraceMinutes == null ? now.cancelGraceMinutes() : cancelGraceMinutes,
                lateGraceMinutes == null ? now.lateGraceMinutes() : lateGraceMinutes,
                extensionHourPrice == null ? now.extensionHourPrice() : WalletService.money(extensionHourPrice));
        if (next.earlyReturnFeePercent().signum() < 0
                || next.earlyReturnFeePercent().compareTo(new BigDecimal("100")) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EARLY_RETURN_FEE",
                    "The early-return fee has to be between 0 and 100 percent");
        }
        if (next.hourlyPrice().signum() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PRICE", "The price per hour must be more than zero");
        }
        if (next.cancelFee().signum() < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CANCEL_FEE",
                    "The cancellation fee cannot be negative");
        }
        if (next.lateGraceMinutes() < 0 || next.lateGraceMinutes() > 1440) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LATE_GRACE",
                    "The late grace period must be between zero and one thousand four hundred and forty minutes");
        }
        if (next.cancelGraceMinutes() < 0 || next.cancelGraceMinutes() > 10080) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CANCEL_GRACE",
                    "The grace period must be between zero and seven days");
        }
        if (next.extensionHourPrice().signum() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_EXTENSION_PRICE",
                    "The price for an extra hour must be more than zero");
        }
        if (next.damageFee().signum() < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DAMAGE_FEE",
                    "The damage fee cannot be negative");
        }
        if (next.minHours() < 1 || next.maxHours() < next.minHours() || next.maxHours() > 24) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_HOURS",
                    "The hours must run from at least one hour up to twenty-four");
        }
        if (next.warnMinutesBefore() < 0 || next.warnMinutesBefore() > 120) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_WARNING",
                    "The warning must be between zero and one hundred and twenty minutes");
        }
        if (next.minTopUp().signum() <= 0 || next.maxTopUp().compareTo(next.minTopUp()) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TOPUP_LIMITS",
                    "The top-up limits are not consistent");
        }
        jdbc.update("UPDATE wallet_settings SET hourly_price = ?, reserve_fee = ?, late_fee_per_hour = ?, "
                        + "warn_minutes_before = ?, min_hours = ?, max_hours = ?, min_topup = ?, max_topup = ?, "
                        + "min_balance_to_rent = ?, gift_per_point = ?, early_return_fee_percent = ?, "
                        + "damage_fee = ?, cancel_fee = ?, cancel_grace_minutes = ?, late_grace_minutes = ?, "
                        + "extension_hour_price = ?, "
                        + "updated_at = CURRENT_TIMESTAMP WHERE id = 1",
                next.hourlyPrice(), next.reserveFee(), next.lateFeePerHour(), next.warnMinutesBefore(),
                next.minHours(), next.maxHours(), next.minTopUp(), next.maxTopUp(), next.minBalanceToRent(),
                next.giftPerPoint(), next.earlyReturnFeePercent(), next.damageFee(),
                next.cancelFee(), next.cancelGraceMinutes(), next.lateGraceMinutes(),
                next.extensionHourPrice());
        return next;
    }

    /**
     * Whether money is being taken at all. It ships off, so a deploy changes nothing
     * about reserving or renting until the owner turns it on from the admin panel.
     */
    public boolean enabled() {
        try {
            Boolean on = jdbc.queryForObject("SELECT enabled FROM wallet_settings WHERE id = 1", Boolean.class);
            return Boolean.TRUE.equals(on);
        } catch (Exception e) {
            return false;
        }
    }

    public void setEnabled(boolean on) {
        jdbc.update("UPDATE wallet_settings SET enabled = ?, updated_at = CURRENT_TIMESTAMP WHERE id = 1", on);
    }

    /** What a customer needs in the wallet before reserving: the fee, or the admin's floor, whichever is higher. */
    public BigDecimal requiredToReserve() {
        Settings s = current();
        return s.minBalanceToRent().compareTo(s.reserveFee()) > 0 ? s.minBalanceToRent() : s.reserveFee();
    }

    public record Settings(BigDecimal hourlyPrice, BigDecimal reserveFee, BigDecimal lateFeePerHour,
                           int warnMinutesBefore, int minHours, int maxHours, BigDecimal minTopUp,
                           BigDecimal maxTopUp, BigDecimal minBalanceToRent, BigDecimal giftPerPoint,
                           BigDecimal earlyReturnFeePercent, BigDecimal damageFee,
                           BigDecimal cancelFee, int cancelGraceMinutes, int lateGraceMinutes,
                           BigDecimal extensionHourPrice) {}
}
