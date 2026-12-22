package com.powerbank.feature.admin.domain;

import com.powerbank.feature.admin.data.ManualReviewRepository;
import com.powerbank.feature.customer.data.UserAccount;
import com.powerbank.feature.notification.domain.NotificationService;
import com.powerbank.feature.rental.data.Rental;
import com.powerbank.feature.reservation.domain.WaitingListService;
import com.powerbank.feature.returnflow.data.InspectionImageRepository;
import com.powerbank.feature.returnflow.data.RentalReturn;
import com.powerbank.feature.returnflow.data.RentalReturnRepository;
import com.powerbank.feature.wallet.domain.WalletService;
import com.powerbank.feature.wallet.domain.WalletSettings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * The money a return holds only moves when a person decides: an approval pays the
 * unused hours back and takes what the time owed, a rejection keeps the refund and
 * charges the damage the owner set.
 */
class ReturnSettlementTest {

    private static final long USER = 12L;
    private static final long RENTAL = 88L;

    private WalletService wallet;
    private WalletSettings settings;
    private ReturnReviewService service;
    private Rental rental;
    private RentalReturn ret;

    @BeforeEach
    void setUp() {
        wallet = mock(WalletService.class);
        settings = mock(WalletSettings.class);
        service = new ReturnReviewService(
                mock(RentalReturnRepository.class), mock(ManualReviewRepository.class),
                mock(InspectionImageRepository.class), mock(WaitingListService.class),
                mock(NotificationService.class), wallet, settings,
                mock(org.springframework.jdbc.core.JdbcTemplate.class));

        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(USER);
        rental = mock(Rental.class);
        when(rental.getId()).thenReturn(RENTAL);
        when(rental.getUser()).thenReturn(user);

        ret = new RentalReturn("RET-TEST1", rental, null, Instant.now(), 30, new BigDecimal("5.00"));
        when(settings.current()).thenReturn(new WalletSettings.Settings(
                new BigDecimal("5.00"), new BigDecimal("2.00"), new BigDecimal("15.00"),
                10, 1, 12, new BigDecimal("20.00"), new BigDecimal("500.00"),
                new BigDecimal("5.00"), new BigDecimal("0.05"), new BigDecimal("15.00"),
                new BigDecimal("100.00"), BigDecimal.ZERO, 0, 0, new BigDecimal("5.00")));
    }

    @Test
    void approvingPaysTheHeldRefundAndTakesWhatIsOwed() {
        ret.hold(new BigDecimal("4.00"), new BigDecimal("3.00"));
        when(wallet.chargeUpTo(eq(USER), eq(new BigDecimal("3.00")), eq(WalletService.RENTAL_SETTLEMENT),
                eq(RENTAL), anyString())).thenReturn(new BigDecimal("3.00"));

        service.settleOnApproval(ret);

        verify(wallet).refundPrepaid(eq(USER), eq(RENTAL), eq(new BigDecimal("4.00")), contains("Unused hours"));
        verify(rental).setOutstandingAmount(new BigDecimal("0.00"));
    }

    @Test
    void approvingLeavesWhatTheWalletCouldNotCoverOwed() {
        ret.hold(BigDecimal.ZERO, new BigDecimal("30.00"));
        when(wallet.chargeUpTo(anyLong(), any(), anyString(), anyLong(), anyString()))
                .thenReturn(new BigDecimal("10.00"));

        service.settleOnApproval(ret);

        verify(wallet, never()).refundPrepaid(anyLong(), anyLong(), any(), anyString());
        verify(rental).setOutstandingAmount(new BigDecimal("20.00"));
    }

    @Test
    void rejectingTakesTheTimeOwedThenTheTypedDamageAmount() {
        ret.hold(new BigDecimal("4.00"), new BigDecimal("3.00"));
        when(wallet.chargeUpTo(eq(USER), eq(new BigDecimal("3.00")), eq(WalletService.RENTAL_SETTLEMENT),
                eq(RENTAL), anyString())).thenReturn(new BigDecimal("3.00"));

        service.settleOnRejection(ret, new BigDecimal("250.00"));

        // The time it ran over first, then the damage amount the person typed, which is taken
        // in full even when the wallet cannot cover it: the balance is allowed to go negative.
        verify(wallet).chargeUpTo(eq(USER), eq(new BigDecimal("3.00")), eq(WalletService.RENTAL_SETTLEMENT),
                eq(RENTAL), anyString());
        verify(wallet).chargeBelowZero(eq(USER), eq(new BigDecimal("250.00")), eq(WalletService.DAMAGE),
                eq(RENTAL), contains("RET-TEST1"), isNull());
        verify(wallet, never()).refundPrepaid(anyLong(), anyLong(), any(), anyString());
        // Only the time the wallet could not cover is left owed; the typed amount is not.
        verify(rental).setOutstandingAmount(org.mockito.ArgumentMatchers.argThat(
                value -> value != null && value.compareTo(BigDecimal.ZERO) == 0));
    }

    @Test
    void rejectingWithoutAnAmountTakesNoDamageMoney() {
        ret.hold(BigDecimal.ZERO, BigDecimal.ZERO);

        service.settleOnRejection(ret, BigDecimal.ZERO);

        verify(wallet, never()).chargeBelowZero(anyLong(), any(), anyString(), any(), anyString(), any());
        verify(rental).setOutstandingAmount(org.mockito.ArgumentMatchers.argThat(
                value -> value != null && value.compareTo(BigDecimal.ZERO) == 0));
    }

    @Test
    void aReturnThatHeldNothingMovesNoMoney() {
        ret.hold(BigDecimal.ZERO, BigDecimal.ZERO);
        when(wallet.chargeUpTo(anyLong(), any(), anyString(), anyLong(), anyString()))
                .thenReturn(new BigDecimal("100.00"));

        service.settleOnRejection(ret);

        verify(wallet, never()).refundPrepaid(anyLong(), anyLong(), any(), anyString());
        verify(rental).setOutstandingAmount(org.mockito.ArgumentMatchers.argThat(
                value -> value != null && value.compareTo(BigDecimal.ZERO) == 0));
    }
}
