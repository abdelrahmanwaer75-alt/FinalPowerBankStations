package com.powerbank.feature.wallet.domain;

import com.powerbank.exception.ApiException;
import com.powerbank.feature.notification.domain.NotificationPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.notification.domain.NotificationPort;

/**
 * The top-up desk against a real (in-memory) table: one request per waiting
 * amount, and money credited once however many times approval is pressed.
 */
class WalletServiceTest {

    private JdbcTemplate jdbc;
    private WalletService wallet;

    @BeforeEach
    void setUp() {
        // One connection, the way a pooled request keeps one: LAST_INSERT_ID() is
        // per connection, and the desk reads it back straight after the insert.
        SingleConnectionDataSource source = new SingleConnectionDataSource(
                "jdbc:h2:mem:wallet;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "", true);
        jdbc = new JdbcTemplate(source);
        jdbc.execute("DROP ALL OBJECTS");
        jdbc.execute("CREATE TABLE wallet_topups ("
                + "id BIGINT AUTO_INCREMENT PRIMARY KEY, "
                + "user_id BIGINT NOT NULL, "
                + "amount DECIMAL(10,2) NOT NULL, "
                + "method VARCHAR(30) NOT NULL, "
                + "reference VARCHAR(120) NULL, "
                + "note VARCHAR(300) NULL, "
                + "status VARCHAR(20) NOT NULL DEFAULT 'PENDING', "
                + "admin_note VARCHAR(300) NULL, "
                + "decided_by BIGINT NULL, "
                + "decided_at TIMESTAMP NULL, "
                + "receipt_at TIMESTAMP NULL, "
                + "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE wallet_accounts ("
                + "user_id BIGINT PRIMARY KEY, balance DECIMAL(10,2) NOT NULL DEFAULT 0.00, "
                + "gift_balance DECIMAL(10,2) NOT NULL DEFAULT 0.00)");
        jdbc.execute("CREATE TABLE wallet_entries ("
                + "id BIGINT AUTO_INCREMENT PRIMARY KEY, user_id BIGINT NOT NULL, kind VARCHAR(30) NOT NULL, "
                + "amount DECIMAL(10,2) NOT NULL, balance_after DECIMAL(10,2) NOT NULL, "
                + "rental_id BIGINT NULL, reservation_id BIGINT NULL, topup_id BIGINT NULL, "
                + "note VARCHAR(200) NULL, created_by BIGINT NULL, reversal_of_entry_id BIGINT NULL, "
                + "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE wallet_settings ("
                + "id BIGINT PRIMARY KEY, hourly_price DECIMAL(10,2), reserve_fee DECIMAL(10,2), "
                + "late_fee_per_hour DECIMAL(10,2), warn_minutes_before INT, min_hours INT, max_hours INT, "
                + "min_topup DECIMAL(10,2), max_topup DECIMAL(10,2), min_balance_to_rent DECIMAL(10,2), "
                + "gift_per_point DECIMAL(10,4), early_return_fee_percent DECIMAL(5,2), "
                + "damage_fee DECIMAL(10,2) NOT NULL DEFAULT 100.00)");
        jdbc.update("INSERT INTO wallet_settings VALUES (1, 5.00, 5.00, 10.00, 20, 1, 12, 20.00, 500.00, 0.00, 0.0500, 15.00, 100.00)");
        wallet = new WalletService(jdbc, new WalletSettings(jdbc), quietNotifications());
    }

    /** The customer is told; in the test nothing has to be delivered. */
    private static NotificationPort quietNotifications() {
        return new NotificationPort() {
            @Override
            public void notifyInApp(long userId, String title, String body) { }

            @Override
            public void notifyUser(long userId, String title, String body) { }
        };
    }

    private int rows(String table) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return n == null ? 0 : n;
    }

    @Test
    void theSameRequestTwiceLeavesOneWaitingRequest() {
        wallet.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);

        ApiException refused = assertThrows(ApiException.class,
                () -> wallet.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null));

        assertEquals("TOPUP_ALREADY_WAITING", refused.getCode());
        assertEquals(1, rows("wallet_topups"), "the second identical request must not be stored");
    }

    @Test
    void aDifferentAmountIsStillAllowed() {
        wallet.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);
        wallet.requestTopUp(7L, new BigDecimal("200.00"), "VODAFONE_CASH", null, null);

        assertEquals(2, rows("wallet_topups"), "a request for a different amount is a different request");
    }

    @Test
    void anotherCustomersSameAmountIsTheirOwnRequest() {
        wallet.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);
        wallet.requestTopUp(8L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);

        assertEquals(2, rows("wallet_topups"));
    }

    @Test
    void onceDecidedTheSameAmountCanBeAskedAgain() {
        WalletService.TopUp first = wallet.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);
        wallet.decideTopUp(1L, first.id(), false, "no transfer seen");

        wallet.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);

        assertEquals(2, rows("wallet_topups"), "a decided request does not block a new one");
    }

    @Test
    void approvingTwiceCreditsOnce() {
        WalletService.TopUp request = wallet.requestTopUp(7L, new BigDecimal("500.00"), "INSTAPAY", null, null);

        wallet.decideTopUp(1L, request.id(), true, null);
        wallet.decideTopUp(1L, request.id(), true, null);

        assertEquals(1, rows("wallet_entries"), "the balance is credited once, however many times it is approved");
        assertEquals(0, new BigDecimal("500.00").compareTo(wallet.balance(7L)));
        assertEquals("APPROVED", wallet.topUp(request.id()).status());
    }

    @Test
    void aRequestBelowTheMinimumIsRefusedBeforeItIsStored() {
        ApiException refused = assertThrows(ApiException.class,
                () -> wallet.requestTopUp(7L, new BigDecimal("5.00"), "INSTAPAY", null, null));

        assertEquals("TOPUP_TOO_SMALL", refused.getCode());
        assertEquals(0, rows("wallet_topups"));
    }

    @Test
    void aCancelledReservationReturnsTheGiftPartAsWell() {
        long user = 7L;
        wallet.credit(user, new BigDecimal("10.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);
        wallet.creditGiftForPoints(user, 20, "RENTAL_COMPLETED");
        assertEquals(0, new BigDecimal("1.00").compareTo(wallet.giftBalance(user)));

        // The fee comes gift-first and then from the paid balance.
        wallet.debit(user, new BigDecimal("5.00"), WalletService.RESERVATION_FEE, null, 77L, null,
                "Reservation fee for RSV-TEST", null);
        // 1.00 of it came out of the gift balance, 4.00 out of the paid balance.
        assertEquals(0, new BigDecimal("6.00").compareTo(wallet.balance(user)));
        assertEquals(0, BigDecimal.ZERO.compareTo(wallet.giftBalance(user)));

        wallet.refundReservationFee(user, 77L);

        assertEquals(0, new BigDecimal("10.00").compareTo(wallet.balance(user)));
        assertEquals(0, new BigDecimal("1.00").compareTo(wallet.giftBalance(user)));
    }

    @Test
    void theReservationFeeIsReturnedOnlyOnce() {
        long user = 8L;
        wallet.credit(user, new BigDecimal("10.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);
        wallet.debit(user, new BigDecimal("5.00"), WalletService.RESERVATION_FEE, null, 88L, null,
                "Reservation fee for RSV-ONCE", null);

        wallet.refundReservationFee(user, 88L);
        wallet.refundReservationFee(user, 88L);

        assertEquals(0, new BigDecimal("10.00").compareTo(wallet.balance(user)));
    }

    @Test
    void aReservationThatWasNeverChargedRefundsNothing() {
        long user = 9L;
        wallet.credit(user, new BigDecimal("10.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);

        wallet.refundReservationFee(user, 999L);

        assertEquals(0, new BigDecimal("10.00").compareTo(wallet.balance(user)));
    }

    @Test
    void unusedHoursComeBackLessTheShareTheShopKeeps() {
        long user = 21L;
        wallet.credit(user, new BigDecimal("50.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);
        // Two hours paid up front, 10.00.
        wallet.debit(user, new BigDecimal("10.00"), WalletService.RENTAL_PREPAID, 500L, null, null,
                "2 hours paid up front", null);
        // One hour used, so 5.00 is unused; 15 percent of that is 0.75 kept, 4.25 back.
        wallet.refundPrepaid(user, 500L, new BigDecimal("4.25"), "Unused hours refunded (15% kept)");
        assertEquals(0, new BigDecimal("44.25").compareTo(wallet.balance(user)));
    }

    @Test
    void aGiftFundedRentalRefundsTheGiftPartToGift() {
        long user = 22L;
        wallet.credit(user, new BigDecimal("10.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);
        wallet.creditGiftForPoints(user, 40, "RENTAL_COMPLETED");
        // 2.00 of gift, so a 10.00 prepaid takes the 2.00 gift first and 8.00 paid.
        wallet.debit(user, new BigDecimal("10.00"), WalletService.RENTAL_PREPAID, 501L, null, null,
                "2 hours paid up front", null);
        wallet.refundPrepaid(user, 501L, new BigDecimal("4.25"), "Unused hours refunded (15% kept)");
        // The gift was a fifth of what was paid, so a fifth of the refund goes back to gift.
        assertEquals(0, new BigDecimal("0.85").compareTo(wallet.giftBalance(user)),
                "gift now " + wallet.giftBalance(user) + ", balance " + wallet.balance(user));
        // 10.00 in the wallet, 8.00 of it spent on the prepaid hours, 3.40 back from the refund.
        assertEquals(0, new BigDecimal("5.40").compareTo(wallet.balance(user)));
    }

    @Test
    void nothingIsRefundedWhenNothingWasPaidUpFront() {
        long user = 23L;
        wallet.credit(user, new BigDecimal("10.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);
        wallet.refundPrepaid(user, 502L, new BigDecimal("5.00"), "Unused hours refunded");
        assertEquals(0, new BigDecimal("10.00").compareTo(wallet.balance(user)));
    }

    @Test
    void anAdminCreditAndAnAdminDebitBothWriteTheirReason() {
        long user = 31L;
        wallet.adjust(1L, user, new BigDecimal("25.00"), "Goodwill for the outage");
        assertEquals(0, new BigDecimal("25.00").compareTo(wallet.balance(user)));
        wallet.adjust(1L, user, new BigDecimal("-10.00"), "Correction of the goodwill");
        assertEquals(0, new BigDecimal("15.00").compareTo(wallet.balance(user)));
    }

    @Test
    void aReversalWritesTheOppositeAndKeepsTheOriginal() {
        long user = 32L;
        wallet.credit(user, new BigDecimal("40.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);
        Long entryId = jdbc.queryForObject(
                "SELECT id FROM wallet_entries WHERE user_id = ? ORDER BY id DESC LIMIT 1", Long.class, user);
        wallet.reverseEntry(1L, entryId, "Added to the wrong account");
        assertEquals(0, BigDecimal.ZERO.compareTo(wallet.balance(user)));
        assertEquals(2, rows("wallet_entries"));
    }

    @Test
    void anEntryCannotBeReversedTwice() {
        long user = 33L;
        wallet.credit(user, new BigDecimal("40.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);
        Long entryId = jdbc.queryForObject(
                "SELECT id FROM wallet_entries WHERE user_id = ? ORDER BY id DESC LIMIT 1", Long.class, user);
        wallet.reverseEntry(1L, entryId, "Mistake");
        var refused = assertThrows(ApiException.class, () -> wallet.reverseEntry(1L, entryId, "Mistake again"));
        assertEquals("ALREADY_REVERSED", refused.getCode());
    }

    @Test
    void aReversalItselfCannotBeReversed() {
        long user = 34L;
        wallet.credit(user, new BigDecimal("40.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);
        Long entryId = jdbc.queryForObject(
                "SELECT id FROM wallet_entries WHERE user_id = ? ORDER BY id DESC LIMIT 1", Long.class, user);
        wallet.reverseEntry(1L, entryId, "Mistake");
        Long reversalId = jdbc.queryForObject(
                "SELECT id FROM wallet_entries WHERE user_id = ? AND kind = ? ORDER BY id DESC LIMIT 1",
                Long.class, user, WalletService.REVERSAL);
        var refused = assertThrows(ApiException.class, () -> wallet.reverseEntry(1L, reversalId, "Again"));
        assertEquals("CANNOT_REVERSE_REVERSAL", refused.getCode());
    }

    @Test
    void aReversalNeedsAReason() {
        long user = 35L;
        wallet.credit(user, new BigDecimal("10.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);
        Long entryId = jdbc.queryForObject(
                "SELECT id FROM wallet_entries WHERE user_id = ? ORDER BY id DESC LIMIT 1", Long.class, user);
        var refused = assertThrows(ApiException.class, () -> wallet.reverseEntry(1L, entryId, "  "));
        assertEquals("REASON_REQUIRED", refused.getCode());
    }

    @Test
    void aManualSubtractionCanLeaveMoneyOwed() {
        long user = 36L;
        wallet.credit(user, new BigDecimal("10.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);
        BigDecimal after = wallet.adjust(1L, user, new BigDecimal("-25.00"), "Damage at the station");
        assertEquals(0, new BigDecimal("-15.00").compareTo(after));
        assertEquals(0, new BigDecimal("-15.00").compareTo(wallet.balance(user)));
        String note = jdbc.queryForObject(
                "SELECT note FROM wallet_entries WHERE user_id = ? ORDER BY id DESC LIMIT 1", String.class, user);
        assertEquals("Damage at the station", note);
    }

    @Test
    void aReversalCanLeaveMoneyOwed() {
        long user = 37L;
        wallet.credit(user, new BigDecimal("30.00"), WalletService.TOPUP, null, null, null, "Top-up approved", null);
        Long entryId = jdbc.queryForObject(
                "SELECT id FROM wallet_entries WHERE user_id = ? ORDER BY id DESC LIMIT 1", Long.class, user);
        wallet.adjust(1L, user, new BigDecimal("-30.00"), "Cash taken at the station");
        BigDecimal after = wallet.reverseEntry(1L, entryId, "Top-up was a duplicate");
        assertEquals(0, new BigDecimal("-30.00").compareTo(after));
    }
}
