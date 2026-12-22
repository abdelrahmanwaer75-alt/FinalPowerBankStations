package com.powerbank.shared.loyalty;

import com.powerbank.exception.ApiException;
import com.powerbank.feature.admin.domain.SettingsService;
import com.powerbank.feature.customer.data.UserAccount;
import com.powerbank.feature.rental.data.Rental;
import com.powerbank.feature.wallet.domain.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Points are the customer's own to spend: nothing turns into money when it is earned, the
 * baseline is what was already paid out before the change, and a redemption moves the points
 * and the money in one go.
 */
@ExtendWith(MockitoExtension.class)
class PointsRedemptionTest {

    private static final long USER = 7L;
    private static final long RENTAL = 31L;

    @Mock private JdbcTemplate jdbc;
    @Mock private SettingsService settings;
    @Mock private WalletService wallet;

    private LoyaltyService loyalty;

    @BeforeEach
    void setUp() {
        loyalty = new LoyaltyService(jdbc, settings, wallet);
    }

    /** Points total as the balance query sees it. */
    private void givenPoints(long total) {
        when(jdbc.queryForObject(contains("SUM(points)"), eq(Long.class), eq(USER))).thenReturn(total);
    }

    /** The points that were already turned into gift balance before the change. */
    private void givenBaseline(long baseline) {
        when(jdbc.query(contains("points_converted_baseline"), any(ResultSetExtractor.class), eq(USER)))
                .thenReturn(baseline);
    }

    @Test
    void whatCanBeRedeemedIsWhatIsLeftAfterTheBaseline() {
        givenPoints(120);
        givenBaseline(100);

        assertEquals(20, loyalty.redeemable(USER));
    }

    @Test
    void pointsAlreadyPaOutAreNeverRedeemableAgain() {
        givenPoints(100);
        givenBaseline(100);

        assertEquals(0, loyalty.redeemable(USER));
    }

    @Test
    void aRedemptionTakesThePointsAndAddsTheMoney() {
        givenPoints(120);
        givenBaseline(20);
        when(wallet.giftPerPoint()).thenReturn(new BigDecimal("0.05"));
        when(wallet.creditPointsRedemption(USER, 40)).thenReturn(new BigDecimal("2.00"));
        when(wallet.giftBalance(USER)).thenReturn(new BigDecimal("2.00"));

        Map<String, Object> result = loyalty.redeem(USER, 40);

        verify(jdbc).update(contains("INSERT INTO point_entries"), eq(USER), eq(-40),
                eq(LoyaltyService.REASON_REDEEMED), any());
        verify(wallet).creditPointsRedemption(USER, 40);
        assertEquals(40, result.get("points"));
        assertEquals(new BigDecimal("2.00"), result.get("amount"));
    }

    @Test
    void morePointsThanTheCustomerHasIsRefused() {
        givenPoints(120);
        givenBaseline(20);
        when(wallet.giftPerPoint()).thenReturn(new BigDecimal("0.05"));

        // 120 points, 20 of them already paid out: 100 can be redeemed, 101 cannot.
        ApiException error = assertThrows(ApiException.class, () -> loyalty.redeem(USER, 101));

        assertEquals("NOT_ENOUGH_POINTS", error.getCode());
        verify(wallet, never()).creditPointsRedemption(anyLong(), anyInt());
        verify(jdbc, never()).update(contains("INSERT INTO point_entries"), any(), any(), any(), any());
    }

    @Test
    void aNumberThatIsNotAPositiveWholeNumberIsRefused() {
        assertEquals("INVALID_POINTS",
                assertThrows(ApiException.class, () -> loyalty.redeem(USER, null)).getCode());
        assertEquals("INVALID_POINTS",
                assertThrows(ApiException.class, () -> loyalty.redeem(USER, 0)).getCode());
        assertEquals("INVALID_POINTS",
                assertThrows(ApiException.class, () -> loyalty.redeem(USER, -5)).getCode());
        verifyNoInteractions(wallet);
    }

    @Test
    void redeemingIsRefusedWhileTheRateIsZero() {
        when(wallet.giftPerPoint()).thenReturn(BigDecimal.ZERO);

        ApiException error = assertThrows(ApiException.class, () -> loyalty.redeem(USER, 10));

        assertEquals("POINTS_NOT_REDEEMABLE", error.getCode());
    }

    @Test
    void earningPointsNoLongerPutsMoneyInTheWallet() {
        UserAccount user = mock(UserAccount.class);
        Rental rental = mock(Rental.class);
        when(rental.getUser()).thenReturn(user);
        when(user.getId()).thenReturn(USER);
        when(rental.getId()).thenReturn(RENTAL);
        when(settings.read()).thenReturn(Map.of("points_per_completed_rental", "10"));
        when(jdbc.update(contains("INSERT INTO point_entries"), eq(USER), eq(10),
                eq(LoyaltyService.REASON_RENTAL), eq(RENTAL), any())).thenReturn(1);
        // No referral: the account was not invited by anyone.
        when(jdbc.query(contains("referred_by_user_id"), any(ResultSetExtractor.class), eq(USER)))
                .thenReturn(null);

        loyalty.awardForCompletedRental(rental);

        verify(wallet, never()).creditGiftForPoints(anyLong(), anyInt(), anyString());
        verify(wallet, never()).creditPointsRedemption(anyLong(), anyInt());
    }
}
