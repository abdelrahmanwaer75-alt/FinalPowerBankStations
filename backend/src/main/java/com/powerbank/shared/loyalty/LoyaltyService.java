package com.powerbank.shared.loyalty;

import com.powerbank.feature.admin.domain.SettingsService;
import com.powerbank.feature.rental.data.Rental;
import com.powerbank.feature.customer.data.UserAccount;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.powerbank.feature.wallet.domain.WalletService;

/**
 * Points and referrals.
 *
 * Every number here comes from the admin settings (points_per_completed_rental,
 * referral_inviter_points, referral_invitee_points), so the owner can change the scheme without
 * a deployment. What is fixed in code: points are earned once per completed rental, a referral is
 * credited once, and only after the invited account's first completed rental.
 */
@Service
@Transactional
public class LoyaltyService {

    public static final String REASON_RENTAL = "RENTAL_COMPLETED";
    public static final String REASON_REFERRAL_INVITER = "REFERRAL_INVITER";
    public static final String REASON_REFERRAL_INVITEE = "REFERRAL_INVITEE";
    public static final String REASON_REDEEMED = "REDEEMED_TO_WALLET";

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SecureRandom random = new SecureRandom();
    private final JdbcTemplate jdbc;
    private final SettingsService settings;
    private final WalletService wallet;

    public LoyaltyService(JdbcTemplate jdbc, SettingsService settings, WalletService wallet) {
        this.jdbc = jdbc;
        this.settings = settings;
        this.wallet = wallet;
    }

    /** The account's own code, created the first time it is asked for. */
    public String referralCode(long userId) {
        String existing = jdbc.query("SELECT referral_code FROM users WHERE id = ?",
                rs -> rs.next() ? rs.getString(1) : null, userId);
        if (existing != null && !existing.isBlank()) return existing;
        for (int attempt = 0; attempt < 8; attempt++) {
            String code = newCode();
            try {
                jdbc.update("UPDATE users SET referral_code = ? WHERE id = ?", code, userId);
                return code;
            } catch (Exception taken) {
                /* someone else has this code; try another */
            }
        }
        throw new IllegalStateException("Could not allocate a referral code");
    }

    /**
     * Records who invited this account. Unknown codes and self-referrals are ignored rather than
     * failing the signup: the account still gets created.
     */
    public void applyReferral(long userId, String code) {
        if (code == null || code.isBlank()) return;
        String normalised = code.trim().toUpperCase();
        Long inviter = jdbc.query("SELECT id FROM users WHERE referral_code = ?",
                rs -> rs.next() ? rs.getLong(1) : null, normalised);
        if (inviter == null || inviter == userId) return;
        jdbc.update("UPDATE users SET referred_by_user_id = ? WHERE id = ? AND referred_by_user_id IS NULL",
                inviter, userId);
    }

    /** Points for finishing a rental, once per rental, plus the referral reward on the first one. */
    public void awardForCompletedRental(Rental rental) {
        long userId = rental.getUser().getId();
        long rentalId = rental.getId();
        int perRental = intSetting("points_per_completed_rental", 10);
        if (perRental > 0) {
            add(userId, perRental, REASON_RENTAL, rentalId);
        }
        creditReferralOnce(userId, rentalId);
    }

    private void creditReferralOnce(long userId, long rentalId) {
        Long inviter = jdbc.query(
                "SELECT referred_by_user_id FROM users WHERE id = ? AND referral_credited_at IS NULL",
                rs -> rs.next() ? (Long) rs.getObject(1) : null, userId);
        if (inviter == null) return;
        int inviterPoints = intSetting("referral_inviter_points", 50);
        int inviteePoints = intSetting("referral_invitee_points", 50);
        jdbc.update("UPDATE users SET referral_credited_at = ? WHERE id = ?",
                Timestamp.from(Instant.now()), userId);
        if (inviterPoints > 0) add(inviter, inviterPoints, REASON_REFERRAL_INVITER, null);
        if (inviteePoints > 0) add(userId, inviteePoints, REASON_REFERRAL_INVITEE, null);
    }

    private void add(long userId, int points, String reason, Long rentalId) {
        int written;
        try {
            written = jdbc.update("INSERT INTO point_entries (user_id, points, reason, rental_id, created_at) "
                            + "VALUES (?, ?, ?, ?, ?)",
                    userId, points, reason, rentalId, Timestamp.from(Instant.now()));
        } catch (Exception duplicate) {
            /* the same rental already earned its points */
            return;
        }
        // Points stay points. The customer turns them into wallet balance by hand, on the
        // points page, so nobody is paid twice and the rate in force is the one they see.
    }

    /** What the customer can still turn into money: new points, not the ones already paid out. */
    @Transactional(readOnly = true)
    public long redeemable(long userId) {
        Long baseline = jdbc.query("SELECT points_converted_baseline FROM users WHERE id = ?",
                rs -> rs.next() ? rs.getLong(1) : 0L, userId);
        long already = baseline == null ? 0 : baseline;
        long left = balance(userId) - already;
        return Math.max(0, left);
    }

    /**
     * Turns points into wallet money: the points leave the account and the money arrives in the
     * same transaction, at the rate the owner has set right now. The gift balance is where it
     * lands, because that is the wallet money points have always produced.
     */
    public Map<String, Object> redeem(long userId, Integer points) {
        if (points == null || points <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_POINTS",
                    "Enter how many points you want to redeem, more than zero.");
        }
        BigDecimal perPoint = wallet.giftPerPoint();
        if (perPoint.signum() <= 0) {
            throw new ApiException(HttpStatus.CONFLICT, "POINTS_NOT_REDEEMABLE",
                    "Turning points into balance is switched off right now. Try again later.");
        }
        long available = redeemable(userId);
        if (points > available) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_ENOUGH_POINTS",
                    "You can redeem " + available + " points and you asked for " + points + ".");
        }
        jdbc.update("INSERT INTO point_entries (user_id, points, reason, rental_id, created_at) "
                        + "VALUES (?, ?, ?, NULL, ?)",
                userId, -points, REASON_REDEEMED, Timestamp.from(Instant.now()));
        BigDecimal amount = wallet.creditPointsRedemption(userId, points);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("points", points);
        result.put("amount", amount);
        result.put("balance", balance(userId));
        result.put("redeemable", redeemable(userId));
        result.put("valuePerPoint", wallet.giftPerPoint());
        Long baseline = jdbc.query("SELECT points_converted_baseline FROM users WHERE id = ?",
                rs -> rs.next() ? rs.getLong(1) : 0L, userId);
        result.put("convertedBaseline", baseline == null ? 0 : baseline);
        result.put("redeemable", redeemable(userId));
        result.put("walletGift", wallet.giftBalance(userId));
        return result;
    }

    @Transactional(readOnly = true)
    public long balance(long userId) {
        Long total = jdbc.queryForObject(
                "SELECT COALESCE(SUM(points), 0) FROM point_entries WHERE user_id = ?", Long.class, userId);
        return total == null ? 0 : total;
    }

    /** Creates the account's code the first time the page asks, so nobody is left without one. */
    public Map<String, Object> summary(long userId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("balance", balance(userId));
        result.put("redeemable", redeemable(userId));
        result.put("valuePerPoint", wallet.giftPerPoint());
        Long baseline = jdbc.query("SELECT points_converted_baseline FROM users WHERE id = ?",
                rs -> rs.next() ? rs.getLong(1) : 0L, userId);
        result.put("convertedBaseline", baseline == null ? 0 : baseline);
        result.put("referralCode", referralCode(userId));
        result.put("rules", Map.of(
                "pointsPerCompletedRental", intSetting("points_per_completed_rental", 10),
                "referralInviterPoints", intSetting("referral_inviter_points", 50),
                "referralInviteePoints", intSetting("referral_invitee_points", 50)));
        List<Map<String, Object>> entries = new ArrayList<>();
        jdbc.query("SELECT points, reason, created_at FROM point_entries WHERE user_id = ? ORDER BY created_at DESC LIMIT 50",
                rs -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("points", rs.getInt("points"));
                    row.put("reason", rs.getString("reason"));
                    row.put("at", rs.getTimestamp("created_at").toInstant().toString());
                    entries.add(row);
                }, userId);
        result.put("history", entries);
        Long invited = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE referred_by_user_id = ?",
                Long.class, userId);
        result.put("invitedCount", invited == null ? 0 : invited);
        return result;
    }

    @Transactional(readOnly = true)
    public String referralCodeReadOnly(long userId) {
        return jdbc.query("SELECT referral_code FROM users WHERE id = ?",
                rs -> rs.next() ? rs.getString(1) : null, userId);
    }

    private int intSetting(String key, int fallback) {
        try {
            String raw = settings.read().get(key);
            return raw == null || raw.isBlank() ? fallback : Integer.parseInt(raw.trim());
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private String newCode() {
        StringBuilder builder = new StringBuilder(8);
        for (int index = 0; index < 8; index++) {
            builder.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return builder.toString();
    }
}
