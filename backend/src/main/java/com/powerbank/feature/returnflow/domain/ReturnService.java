package com.powerbank.feature.returnflow.domain;

import com.powerbank.feature.returnflow.presentation.ImageResponse;
import com.powerbank.feature.returnflow.presentation.ReturnResponse;
import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static com.powerbank.shared.Errors.conflict;
import static com.powerbank.shared.References.of;
import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.station.data.StationStatus;
import com.powerbank.feature.station.data.PowerBankStatus;
import com.powerbank.feature.station.data.StationRepository;
import com.powerbank.feature.station.data.PowerBankRepository;
import com.powerbank.feature.reservation.data.ReservationStatus;
import com.powerbank.feature.rental.data.Rental;
import com.powerbank.feature.rental.data.RentalPricingSnapshot;
import com.powerbank.feature.rental.data.RentalPricingSnapshotRepository;
import com.powerbank.feature.rental.data.RentalRepository;
import com.powerbank.feature.rental.data.RentalStatus;
import com.powerbank.feature.rental.domain.RentalService;
import com.powerbank.feature.returnflow.data.ImageOwnerType;
import com.powerbank.feature.returnflow.data.InspectionImageRepository;
import com.powerbank.feature.returnflow.data.RentalReturn;
import com.powerbank.feature.returnflow.data.RentalReturnRepository;
import com.powerbank.feature.returnflow.data.ReturnStatus;
import com.powerbank.shared.loyalty.LoyaltyService;
import com.powerbank.feature.pricing.domain.PricingCalculator;
import com.powerbank.feature.wallet.domain.WalletService;
import com.powerbank.feature.wallet.domain.WalletSettings;

@Service
@Transactional
public class ReturnService {

    /** Devices physically docked at a station. These count against its capacity. */
    public static final Set<PowerBankStatus> DOCKED = Set.of(
            PowerBankStatus.AVAILABLE, PowerBankStatus.RESERVED, PowerBankStatus.RETURNED_PENDING_REVIEW);

    private final RentalRepository rentals;
    private final StationRepository stations;
    private final PowerBankRepository powerBanks;
    private final RentalPricingSnapshotRepository snapshots;
    private final RentalReturnRepository returns;
    private final InspectionImageRepository images;
    private final LoyaltyService loyalty;
    private final WalletService wallet;
    private final WalletSettings walletSettings;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public ReturnService(RentalRepository rentals, StationRepository stations, PowerBankRepository powerBanks,
                         RentalPricingSnapshotRepository snapshots, RentalReturnRepository returns,
                         InspectionImageRepository images, LoyaltyService loyalty, WalletService wallet,
                         WalletSettings walletSettings, org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.rentals = rentals;
        this.stations = stations;
        this.powerBanks = powerBanks;
        this.snapshots = snapshots;
        this.returns = returns;
        this.images = images;
        this.loyalty = loyalty;
        this.wallet = wallet;
        this.walletSettings = walletSettings;
        this.jdbc = jdbc;
    }

    public ReturnResponse create(long userId, long rentalId, long returnStationId) {
        Rental rental = rentals.findByIdAndUserId(rentalId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RENTAL_NOT_FOUND", "Rental not found"));
        if (rental.getStatus() != RentalStatus.ACTIVE) {
            throw conflict("RENTAL_NOT_ACTIVE", "This rental is already closed");
        }

        Station station = stations.findById(returnStationId)
                .filter(s -> s.getStatus() == StationStatus.ACTIVE)
                .orElseThrow(() -> conflict("STATION_UNAVAILABLE", "This station does not accept returns right now"));

        long docked = powerBanks.countDockedAt(station.getId(), DOCKED);
        if (docked >= station.getTotalCapacity()) {
            throw conflict("STATION_FULL", "This station is full. Choose another station.");
        }

        RentalPricingSnapshot snap = snapshots.findByRentalId(rental.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "SNAPSHOT_MISSING",
                        "Pricing record is missing for this rental"));

        Instant now = Instant.now();
        long minutes = RentalService.minutesBetween(rental.getStartTime(), now);
        BigDecimal reservationFee = PricingCalculator.money(rental.getReservationFee());
        BigDecimal lateFee;
        BigDecimal cost;
        BigDecimal heldRefund = PricingCalculator.money(BigDecimal.ZERO);
        BigDecimal heldCharge = PricingCalculator.money(BigDecimal.ZERO);
        if (rental.getPrepaidAmount() != null) {
            // The hours were bought up front: bill the hours actually used, count the hours
            // beyond the ones bought as late, and leave an early return at the price paid.
            WalletSettings.Settings money = walletSettings.current();
            int usedHours = WalletService.billableHours(minutes);
            int plannedHours = rental.getPlannedMinutes() == null ? 0 : rental.getPlannedMinutes() / 60;
            // Minutes the owner gives away before the late fee starts, counted off the same clock
            // the running-rental job uses, so the two never disagree about the first late hour.
            int graceMinutes = money.lateGraceMinutes();
            int lateMinutes = Math.max(0, (int) minutes - (rental.getPlannedMinutes() == null
                    ? 0 : rental.getPlannedMinutes()) - graceMinutes);
            int lateHours = lateMinutes / 60;
            BigDecimal due = PricingCalculator.money(
                    money.hourlyPrice().multiply(BigDecimal.valueOf(usedHours)));
            lateFee = PricingCalculator.money(
                    money.lateFeePerHour().multiply(BigDecimal.valueOf(lateHours)));
            // The running rental already took whole late hours from the wallet as they passed.
            // Only the hours it has not taken yet are still owed here.
            int chargedWhileRunning = lateHoursAlreadyCharged(rental.getId());
            int lateHoursLeft = Math.max(0, lateHours - chargedWhileRunning);
            BigDecimal lateFeeStillOwed = PricingCalculator.money(
                    money.lateFeePerHour().multiply(BigDecimal.valueOf(lateHoursLeft)));
            BigDecimal owed = due.add(lateFeeStillOwed).subtract(rental.getPrepaidAmount());
            if (owed.signum() < 0) owed = BigDecimal.ZERO;
            // Nothing moves yet: the return is decided by a person first. The extra time it
            // owes is written on the return and taken on approval, so no wallet is charged
            // for a return that staff may still reject.
            heldCharge = PricingCalculator.money(owed);
            cost = PricingCalculator.money(rental.getPrepaidAmount().add(owed));
            // Came back early: the hours that were paid for and not used go back, less the
            // share the owner keeps. A rental that ran past its hours owes money instead,
            // and the late-fee path above has already dealt with it.
            if (usedHours < plannedHours) {
                BigDecimal unused = PricingCalculator.money(
                        money.hourlyPrice().multiply(BigDecimal.valueOf(plannedHours - usedHours)));
                BigDecimal kept = PricingCalculator.money(unused
                        .multiply(money.earlyReturnFeePercent())
                        .divide(BigDecimal.valueOf(100), 4, java.math.RoundingMode.HALF_UP));
                BigDecimal back = PricingCalculator.money(unused.subtract(kept));
                // Held, not paid: it reaches the wallet only when the photos are approved.
                heldRefund = back;
            }
        } else {
            // Rentals started before the wallet existed are still billed per minute.
            BigDecimal rentalCost = PricingCalculator.cost(snap.getBaseFee(), snap.getPricePerMinute(),
                    snap.getDailyMaxFee(), snap.getFreeMinutes(), minutes);
            Integer bookedMinutes = rental.getReservation() == null ? null : rental.getReservation().getDurationMinutes();
            lateFee = PricingCalculator.lateFee(snap.getLateFee(), bookedMinutes,
                    snap.getFreeMinutes(), minutes);
            cost = rentalCost.add(reservationFee).add(lateFee);
        }

        rental.setLateFee(lateFee);
        rental.complete(now, (int) minutes, cost);
        // Finishing a rental earns points; the first one also settles the referral reward.
        loyalty.awardForCompletedRental(rental);

        // The reservation is finished with the rental. Leaving it open keeps the device's unique
        // open-reservation key occupied, which stops the next customer from reserving it.
        if (rental.getReservation() != null
                && rental.getReservation().getStatus() != ReservationStatus.CANCELLED) {
            rental.getReservation().setStatus(ReservationStatus.CANCELLED);
            rental.getReservation().setCancelledAt(now);
        }

        // The device waits for inspection before it becomes AVAILABLE again.
        PowerBank bank = rental.getPowerBank();
        bank.setStation(station);
        bank.setStatus(PowerBankStatus.RETURNED_PENDING_REVIEW);

        RentalReturn ret = new RentalReturn(of("RET"), rental, station, now, (int) minutes, cost);
        // A return is not queued for staff review until the customer adds a photo.
        ret.setStatus(ReturnStatus.AWAITING_PHOTOS);
        ret.hold(heldRefund, heldCharge);
        returns.save(ret);
        return toResponse(ret, List.of());
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public ReturnResponse get(long userId, long id) {
        RentalReturn ret = owned(userId, id);
        return toResponse(ret, imagesOf(id));
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public String status(long userId, long id) {
        return owned(userId, id).getStatus().name();
    }

    RentalReturn owned(long userId, long id) {
        return returns.findByIdAndRentalUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RETURN_NOT_FOUND", "Return not found"));
    }

    public RentalReturn ownedForStaff(long id) {
        return returns.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RETURN_NOT_FOUND", "Return not found"));
    }

    /** Whole late hours the running-rental job already took; zero when that column is not there. */
    private int lateHoursAlreadyCharged(Long rentalId) {
        if (!com.powerbank.config.LateChargeSchema.ready) return 0;
        try {
            Integer hours = jdbc.queryForObject(
                    "SELECT late_hours_charged FROM rentals WHERE id = ?", Integer.class, rentalId);
            return hours == null ? 0 : hours;
        } catch (Exception ignored) {
            return 0;
        }
    }

    List<ImageResponse> imagesOf(long returnId) {
        return images.findByOwnerTypeAndOwnerIdOrderByIdAsc(ImageOwnerType.RETURN, returnId).stream()
                .map(i -> new ImageResponse(i.getId(), i.getOriginalName(), i.getMimeType(), i.getFileSize()))
                .toList();
    }

    ReturnResponse toResponse(RentalReturn r, List<ImageResponse> imgs) {
        var rental = r.getRental();
        return new ReturnResponse(
                r.getId(), r.getReference(), rental.getId(), r.getStatus().name(),
                r.getReturnStation().getName(), r.getReturnStation().getNameAr(),
                r.getReturnStation().getNameEn(), r.getReturnedAt(),
                r.getFinalDurationMinutes(), r.getFinalCost(),
                PricingCalculator.money(rental.getReservationFee()),
                PricingCalculator.money(rental.getLateFee()),
                r.getRejectionAmount(), r.getRejectionReason(), imgs);
    }
}
