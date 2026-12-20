package com.powerbank.service;

import com.powerbank.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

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
                + "note VARCHAR(200) NULL, created_by BIGINT NULL, "
                + "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE wallet_settings ("
                + "id BIGINT PRIMARY KEY, hourly_price DECIMAL(10,2), reserve_fee DECIMAL(10,2), "
                + "late_fee_per_hour DECIMAL(10,2), warn_minutes_before INT, min_hours INT, max_hours INT, "
                + "min_topup DECIMAL(10,2), max_topup DECIMAL(10,2), min_balance_to_rent DECIMAL(10,2), "
                + "gift_per_point DECIMAL(10,4))");
        jdbc.update("INSERT INTO wallet_settings VALUES (1, 5.00, 5.00, 10.00, 20, 1, 12, 20.00, 500.00, 0.00, 0.0500)");
        wallet = new WalletService(jdbc, new WalletSettings(jdbc), quietNotifications());
    }

    /** The customer is told; in the test nothing has to be delivered. */
    private static NotificationService quietNotifications() {
        return new NotificationService(null, null, null) {
            @Override
            public void notifyInApp(long userId, String title, String body) { }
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
}
