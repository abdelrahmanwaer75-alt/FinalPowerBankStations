package com.powerbank.service;

import com.powerbank.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The top-up desk against a real (in-memory) table: one request per waiting
 * amount, and money credited once however many times approval is pressed.
 */
class TopUpDeskTest {

    private JdbcTemplate jdbc;
    private RecordingLedger ledger;
    private TopUpDesk desk;

    @BeforeEach
    void setUp() {
        // One connection, the way a pooled request keeps one: LAST_INSERT_ID() is
        // per connection, and the desk reads it back straight after the insert.
        SingleConnectionDataSource source = new SingleConnectionDataSource(
                "jdbc:h2:mem:topups;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "", true);
        jdbc = new JdbcTemplate(source);
        jdbc.execute("DROP TABLE IF EXISTS wallet_topups");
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
        ledger = new RecordingLedger();
        desk = new TopUpDesk(jdbc, new FixedSettings(), ledger, new QuietNotifications());
    }

    private int rows() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM wallet_topups", Integer.class);
        return n == null ? 0 : n;
    }

    @Test
    void theSameRequestTwiceLeavesOneWaitingRequest() {
        desk.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);

        ApiException refused = assertThrows(ApiException.class,
                () -> desk.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null));

        assertEquals("TOPUP_ALREADY_WAITING", refused.getCode());
        assertEquals(1, rows(), "the second identical request must not be stored");
    }

    @Test
    void aDifferentAmountIsStillAllowed() {
        desk.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);
        desk.requestTopUp(7L, new BigDecimal("200.00"), "VODAFONE_CASH", null, null);

        assertEquals(2, rows(), "a request for a different amount is a different request");
    }

    @Test
    void anotherCustomersSameAmountIsTheirOwnRequest() {
        desk.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);
        desk.requestTopUp(8L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);

        assertEquals(2, rows());
    }

    @Test
    void onceDecidedTheSameAmountCanBeAskedAgain() {
        WalletService.TopUp first = desk.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);
        desk.decideTopUp(1L, first.id(), false, "no transfer seen");

        desk.requestTopUp(7L, new BigDecimal("500.00"), "VODAFONE_CASH", null, null);

        assertEquals(2, rows(), "a decided request does not block a new one");
    }

    @Test
    void approvingTwiceCreditsOnce() {
        WalletService.TopUp request = desk.requestTopUp(7L, new BigDecimal("500.00"), "INSTAPAY", null, null);

        desk.decideTopUp(1L, request.id(), true, null);
        desk.decideTopUp(1L, request.id(), true, null);

        assertEquals(1, ledger.credits.size(), "the balance is credited once, however many times it is approved");
        assertEquals(new BigDecimal("500.00"), ledger.credits.get(0));
        assertEquals("APPROVED", desk.topUp(request.id()).status());
    }

    @Test
    void aRequestBelowTheMinimumIsRefusedBeforeItIsStored() {
        ApiException refused = assertThrows(ApiException.class,
                () -> desk.requestTopUp(7L, new BigDecimal("5.00"), "INSTAPAY", null, null));

        assertEquals("TOPUP_TOO_SMALL", refused.getCode());
        assertEquals(0, rows());
    }

    /** The settings the owner described: 20 to 500 EGP per top-up. */
    private static final class FixedSettings implements IWalletSettings {
        private final WalletSettings.Settings settings = new WalletSettings.Settings(
                new BigDecimal("5.00"), new BigDecimal("5.00"), new BigDecimal("10.00"),
                20, 1, 12, new BigDecimal("20.00"), new BigDecimal("500.00"),
                new BigDecimal("0.00"), new BigDecimal("0.05"));

        public WalletSettings.Settings current() { return settings; }

        public WalletSettings.Settings update(BigDecimal a, BigDecimal b, BigDecimal c, Integer d, Integer e,
                                              Integer f, BigDecimal g, BigDecimal h, BigDecimal i, BigDecimal j) {
            return settings;
        }

        public boolean enabled() { return true; }

        public void setEnabled(boolean on) { }

        public BigDecimal requiredToReserve() { return BigDecimal.ZERO; }
    }

    /** The customer is told; in the test nothing has to be delivered. */
    private static final class QuietNotifications implements INotificationService {
        public java.util.List<com.powerbank.dto.NotificationResponse> list(long userId) { return List.of(); }

        public long unreadCount(long userId) { return 0; }

        public void markRead(long userId, long id) { }

        public void markAllRead(long userId) { }

        public void notifyInApp(long userId, String title, String body) { }

        public void notifyUser(long userId, String title, String body) { }
    }

    /** Records what reached the ledger, so a double credit shows up as two entries. */
    private static final class RecordingLedger implements IWalletLedger {
        private final List<BigDecimal> credits = new ArrayList<>();

        public void ensureAccount(long userId) { }

        public BigDecimal balance(long userId) { return BigDecimal.ZERO; }

        public BigDecimal giftBalance(long userId) { return BigDecimal.ZERO; }

        public BigDecimal totalBalance(long userId) { return BigDecimal.ZERO; }

        public BigDecimal creditGiftForPoints(long userId, int points, String reason) { return BigDecimal.ZERO; }

        public BigDecimal debit(long userId, BigDecimal amount, String kind, Long rentalId, Long reservationId,
                                Long topUpId, String note, Long createdBy) {
            return BigDecimal.ZERO;
        }

        public BigDecimal credit(long userId, BigDecimal amount, String kind, Long rentalId, Long reservationId,
                                 Long topUpId, String note, Long createdBy) {
            credits.add(amount);
            return amount;
        }

        public List<WalletService.Entry> entries(long userId, int limit) { return List.of(); }
    }
}
