package com.powerbank.feature.rental.domain;

import com.powerbank.exception.ApiException;
import com.powerbank.feature.pricing.data.PricingPlan;
import com.powerbank.feature.pricing.data.PricingPlanRepository;
import com.powerbank.feature.rental.data.Rental;
import com.powerbank.feature.rental.data.RentalPricingSnapshot;
import com.powerbank.feature.rental.data.RentalPricingSnapshotRepository;
import com.powerbank.feature.rental.data.RentalRepository;
import com.powerbank.feature.rental.data.RentalStatus;
import com.powerbank.feature.reservation.data.Reservation;
import com.powerbank.feature.reservation.data.ReservationRepository;
import com.powerbank.feature.reservation.data.ReservationStatus;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.customer.data.UserAccount;
import com.powerbank.feature.wallet.domain.WalletService;
import com.powerbank.feature.wallet.domain.WalletSettings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Buying extra hours on a running rental: the money, the limit, and a unit someone else holds. */
class RentalExtensionTest {

    private static final long USER = 7L;
    private static final long RENTAL = 41L;

    private RentalRepository rentals;
    private ReservationRepository reservations;
    private WalletService wallet;
    private WalletSettings settings;
    private RentalService service;
    private Rental rental;
    private PowerBank bank;

    @BeforeEach
    void setUp() {
        rentals = mock(RentalRepository.class);
        reservations = mock(ReservationRepository.class);
        wallet = mock(WalletService.class);
        settings = mock(WalletSettings.class);
        PricingPlanRepository plans = mock(PricingPlanRepository.class);
        RentalPricingSnapshotRepository snapshots = mock(RentalPricingSnapshotRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);

        service = new RentalService(reservations, rentals, plans, snapshots, wallet, settings, jdbc);

        UserAccount user = mock(UserAccount.class);
        when(user.getId()).thenReturn(USER);

        bank = mock(PowerBank.class);
        when(bank.getId()).thenReturn(3L);
        when(bank.getSerialNumber()).thenReturn("PB-TEST-1");

        Station station = mock(Station.class);
        when(station.getName()).thenReturn("Central Station");
        when(station.getNameAr()).thenReturn("المحطة المركزية");
        when(station.getNameEn()).thenReturn("Central Station");
        when(station.getId()).thenReturn(1L);

        rental = mock(Rental.class);
        when(rental.getId()).thenReturn(RENTAL);
        when(rental.getReference()).thenReturn("RNT-TEST1");
        when(rental.getStatus()).thenReturn(RentalStatus.ACTIVE);
        when(rental.getUser()).thenReturn(user);
        when(rental.getPowerBank()).thenReturn(bank);
        when(rental.getPickupStation()).thenReturn(station);
        when(rental.getStartTime()).thenReturn(Instant.now().minusSeconds(600));
        when(rental.getPlannedMinutes()).thenReturn(60);
        when(rental.getPrepaidAmount()).thenReturn(new BigDecimal("5.00"));
        when(rental.getReservationFee()).thenReturn(new BigDecimal("2.00"));
        when(rental.getLateFee()).thenReturn(BigDecimal.ZERO);

        RentalPricingSnapshot snap = mock(RentalPricingSnapshot.class);
        when(snap.getPlanName()).thenReturn("Standard");
        when(snap.getPricePerMinute()).thenReturn(new BigDecimal("0.10"));

        when(rentals.findByIdAndUserId(RENTAL, USER)).thenReturn(Optional.of(rental));
        when(snapshots.findByRentalId(RENTAL)).thenReturn(Optional.of(snap));
        when(reservations.findByPowerBankIdAndStatus(anyLong(), any())).thenReturn(List.of());

        when(settings.enabled()).thenReturn(true);
        when(settings.current()).thenReturn(new WalletSettings.Settings(
                new BigDecimal("5.00"), new BigDecimal("2.00"), new BigDecimal("15.00"),
                10, 1, 12, new BigDecimal("20.00"), new BigDecimal("500.00"),
                new BigDecimal("5.00"), new BigDecimal("0.05"), new BigDecimal("15.00"),
                new BigDecimal("100.00"), BigDecimal.ZERO, 0, 0, new BigDecimal("5.00")));
        when(wallet.balance(USER)).thenReturn(new BigDecimal("100.00"));
    }

    @Test
    void buyingHoursAddsThemAndTakesTheMoney() {
        var response = service.extend(USER, RENTAL, 2);

        verify(rental).setPlannedMinutes(180);
        verify(rental).setPrepaidAmount(new BigDecimal("15.00"));
        verify(wallet).debit(eq(USER), eq(new BigDecimal("10.00")), eq(WalletService.RENTAL_PREPAID),
                eq(RENTAL), isNull(), isNull(), eq("2 extra hour(s)"), isNull());
        assertEquals("RNT-TEST1", response.reference());
    }

    @Test
    void aWalletThatCannotCoverTheHoursRefusesTheExtension() {
        when(wallet.balance(USER)).thenReturn(new BigDecimal("4.00"));

        ApiException error = assertThrows(ApiException.class, () -> service.extend(USER, RENTAL, 2));

        assertEquals("INSUFFICIENT_BALANCE", error.getCode());
        verify(wallet, never()).debit(anyLong(), any(), anyString(), any(), any(), any(), any(), any());
        verify(rental, never()).setPlannedMinutes(anyInt());
    }

    @Test
    void aUnitHeldForAnotherCustomerCannotBeExtended() {
        Reservation other = mock(Reservation.class);
        UserAccount another = mock(UserAccount.class);
        when(another.getId()).thenReturn(99L);
        when(other.getUser()).thenReturn(another);
        when(other.getExpiresAt()).thenReturn(Instant.now().plusSeconds(3600));
        when(reservations.findByPowerBankIdAndStatus(eq(3L), eq(ReservationStatus.PENDING)))
                .thenReturn(List.of(other));

        ApiException error = assertThrows(ApiException.class, () -> service.extend(USER, RENTAL, 1));

        assertEquals("POWERBANK_RESERVED", error.getCode());
        verify(wallet, never()).debit(anyLong(), any(), anyString(), any(), any(), any(), any(), any());
    }

    @Test
    void theHoursMayNotRunPastTheMostTheOwnerSells() {
        ApiException error = assertThrows(ApiException.class, () -> service.extend(USER, RENTAL, 12));

        assertEquals("INVALID_HOURS", error.getCode());
    }

    @Test
    void aClosedRentalCannotBeExtended() {
        when(rental.getStatus()).thenReturn(RentalStatus.COMPLETED);

        ApiException error = assertThrows(ApiException.class, () -> service.extend(USER, RENTAL, 1));

        assertEquals("RENTAL_NOT_ACTIVE", error.getCode());
    }
}
