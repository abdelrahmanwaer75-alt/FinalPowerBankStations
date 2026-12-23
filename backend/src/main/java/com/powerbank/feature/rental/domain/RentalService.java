package com.powerbank.feature.rental.domain;

import com.powerbank.feature.rental.presentation.RentalResponse;
import com.powerbank.exception.ApiException;
import datastructure.hashtable.HashTable;
import datastructure.linkedlist.ActiveRentalList;
import datastructure.linkedlist.RentalHistoryList;
import datastructure.models.RentalRecord;
import datastructure.sorting.Sorting;
import datastructure.stack.ArrayStack;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static com.powerbank.shared.Errors.conflict;
import static com.powerbank.shared.References.of;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.station.data.PowerBankStatus;
import com.powerbank.feature.reservation.data.Reservation;
import com.powerbank.feature.reservation.data.ReservationStatus;
import com.powerbank.feature.reservation.data.ReservationRepository;
import com.powerbank.feature.rental.data.Rental;
import com.powerbank.feature.rental.data.RentalPricingSnapshot;
import com.powerbank.feature.rental.data.RentalPricingSnapshotRepository;
import com.powerbank.feature.rental.data.RentalRepository;
import com.powerbank.feature.rental.data.RentalStatus;
import com.powerbank.feature.pricing.data.PricingPlan;
import com.powerbank.feature.pricing.data.PricingPlanRepository;
import com.powerbank.feature.pricing.domain.PricingCalculator;
import com.powerbank.feature.wallet.domain.WalletService;
import com.powerbank.feature.wallet.domain.WalletSettings;

@Service
@Transactional
public class RentalService {

    private final ReservationRepository reservations;
    private final RentalRepository rentals;
    private final PricingPlanRepository plans;
    private final RentalPricingSnapshotRepository snapshots;
    private final WalletService wallet;
    private final WalletSettings walletSettings;
    private final JdbcTemplate jdbc;

    public RentalService(ReservationRepository reservations, RentalRepository rentals,
                         PricingPlanRepository plans, RentalPricingSnapshotRepository snapshots,
                         WalletService wallet, WalletSettings walletSettings, JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.reservations = reservations;
        this.rentals = rentals;
        this.plans = plans;
        this.snapshots = snapshots;
        this.wallet = wallet;
        this.walletSettings = walletSettings;
    }

    public RentalResponse start(long userId, long reservationId, Integer hours) {
        Reservation r = reservations.findById(reservationId)
                .filter(x -> x.getUser().getId() == userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND", "Reservation not found"));

        if (r.getStatus() == ReservationStatus.PENDING && r.getExpiresAt().isBefore(Instant.now())) {
            r.setStatus(ReservationStatus.EXPIRED);
            if (r.getPowerBank() != null && r.getPowerBank().getStatus() == PowerBankStatus.RESERVED) {
                r.getPowerBank().setStatus(PowerBankStatus.AVAILABLE);
            }
            throw conflict("RESERVATION_EXPIRED", "This reservation expired. Reserve again.");
        }
        if (r.getStatus() != ReservationStatus.PENDING) {
            throw conflict("RESERVATION_NOT_ACTIVE", "This reservation can no longer be started");
        }
        BigDecimal owed = wallet.outstanding(userId);
        if (owed.signum() > 0) {
            throw conflict("OUTSTANDING_BALANCE",
                    "You still owe " + owed.toPlainString() + " from an earlier rental. Clear it first.");
        }

        PricingPlan plan = plans.findFirstByActiveTrueOrderByIdDesc()
                .orElseThrow(() -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "NO_PRICING_PLAN",
                        "No pricing plan is active. Ask an administrator."));

        // The hours are bought here, out of the wallet, before the device leaves the station.
        WalletSettings.Settings money = walletSettings.current();
        int bought = hours == null ? money.minHours() : hours;
        if (bought < money.minHours() || bought > money.maxHours()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_HOURS",
                    "Choose between " + money.minHours() + " and " + money.maxHours() + " hours");
        }
        boolean walletOn = walletSettings.enabled();
        BigDecimal prepaid = PricingCalculator.money(money.hourlyPrice().multiply(BigDecimal.valueOf(bought)));
        if (walletOn && wallet.balance(userId).compareTo(prepaid) < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_BALANCE",
                    "Your wallet does not cover EGP " + prepaid.toPlainString() + " for " + bought
                            + " hours. Top up in your wallet, or choose fewer hours.");
        }

        // The reservation becomes "ACTIVE" (in use). The device moves from RESERVED to RENTED.
        r.setStatus(ReservationStatus.ACTIVE);
        PowerBank bank = r.getPowerBank();
        bank.setStatus(PowerBankStatus.RENTED);

        Instant now = Instant.now();
        Rental rental = new Rental(of("RNT"), r.getUser(), bank, r.getStation(), r, plan, now);
        // The reservation fee is charged once, when the device is actually taken, from the
        // wallet setting. Recording the plan's fee instead made the rental show a different
        // number from the one the customer had been charged.
        rental.setReservationFee(walletOn
                ? PricingCalculator.money(money.reserveFee())
                : PricingCalculator.money(plan.getReservationFee()));
        rental.setLateFee(PricingCalculator.money(java.math.BigDecimal.ZERO));
        rental.setPlannedMinutes(bought * 60);
        // Nothing is prepaid while the wallet is off, so the return bills per minute as it always did.
        rental.setPrepaidAmount(walletOn ? prepaid : null);
        rentals.save(rental);
        snapshots.save(new RentalPricingSnapshot(rental, plan));
        // Taken after the rental exists so the ledger entry can point at it. A failure here
        // rolls the whole start back, so no device leaves without being paid for.
        if (walletOn) {
            wallet.debit(userId, prepaid, WalletService.RENTAL_PREPAID, rental.getId(), reservationId, null,
                    bought + " hours paid up front", null);
        }

        return toResponse(rental, snapshotFor(rental));
    }

    /**
     * Buys more hours on a rental that is already running. The price is the hourly price in
     * force, taken from the wallet now, and the countdown moves to the new end. A unit that
     * someone else is already holding cannot be extended past that hold.
     */
    public RentalResponse extend(long userId, long rentalId, int hours) {
        Rental rental = rentals.findByIdAndUserId(rentalId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RENTAL_NOT_FOUND", "Rental not found"));
        if (rental.getStatus() != RentalStatus.ACTIVE) {
            throw conflict("RENTAL_NOT_ACTIVE", "This rental is already closed");
        }
        if (!walletSettings.enabled()) {
            throw conflict("WALLET_DISABLED", "Extra hours are bought from the wallet, and the wallet is off.");
        }
        WalletSettings.Settings money = walletSettings.current();
        int planned = rental.getPlannedMinutes() == null ? 0 : rental.getPlannedMinutes() / 60;
        int total = planned + hours;
        if (hours < 1 || total > money.maxHours()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_HOURS",
                    "You can extend up to " + Math.max(0, money.maxHours() - planned)
                            + " more hour(s) on this rental");
        }
        // Someone holding this unit for later means it has to come back on time.
        var waiting = reservations.findByPowerBankIdAndStatus(
                rental.getPowerBank().getId(), ReservationStatus.PENDING);
        boolean held = waiting.stream().anyMatch(r -> r.getUser().getId() != userId
                && r.getExpiresAt() != null && r.getExpiresAt().isAfter(Instant.now()));
        if (held) {
            throw conflict("POWERBANK_RESERVED",
                    "This PowerBank is held for another customer, so it cannot be extended.");
        }
        BigDecimal price = PricingCalculator.money(money.extensionHourPrice().multiply(BigDecimal.valueOf(hours)));
        if (wallet.balance(userId).compareTo(price) < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_BALANCE",
                    "Your wallet does not cover EGP " + price.toPlainString() + " for " + hours
                            + " more hour(s). Top up in your wallet.");
        }
        rental.setPlannedMinutes(total * 60);
        rental.setPrepaidAmount(PricingCalculator.money(
                (rental.getPrepaidAmount() == null ? BigDecimal.ZERO : rental.getPrepaidAmount()).add(price)));
        rentals.save(rental);
        wallet.debit(userId, price, WalletService.RENTAL_PREPAID, rental.getId(),
                rental.getReservation() == null ? null : rental.getReservation().getId(), null,
                hours + " extra hour(s)", null);
        return toResponse(rental, snapshotFor(rental));
    }

    @Transactional(readOnly = true)
    public List<RentalResponse> active(long userId) {
        List<Rental> rows = rentals.findByUserIdAndStatus(userId, RentalStatus.ACTIVE);
        HashTable<Long, Rental> byId = new HashTable<>();
        ActiveRentalList active = new ActiveRentalList();
        for (Rental row : rows) {
            byId.put(row.getId(), row);
            active.insert(toDataStructureRecord(row));
        }
        RentalRecord[] activeRecords = java.util.Arrays.stream(active.toArray())
                .toArray(RentalRecord[]::new);
        Sorting.sortRentalsByDate(activeRecords);
        ArrayStack<RentalRecord> newestActive = new ArrayStack<>(Math.max(1, activeRecords.length));
        for (RentalRecord record : activeRecords) newestActive.push(record);
        java.util.List<RentalRecord> activeNewestFirst = new java.util.ArrayList<>(activeRecords.length);
        while (!newestActive.isEmpty()) activeNewestFirst.add(newestActive.pop());
        return activeNewestFirst.stream()
                .map(record -> byId.get(record.getId()))
                .filter(java.util.Objects::nonNull)
                .map(r -> toResponse(r, snapshotFor(r)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RentalResponse> history(long userId) {
        List<Rental> rows = rentals.findByUserId(userId);
        HashTable<Long, Rental> byId = new HashTable<>();
        ActiveRentalList active = new ActiveRentalList();
        RentalHistoryList completed = new RentalHistoryList();
        for (Rental row : rows) {
            byId.put(row.getId(), row);
            RentalRecord record = toDataStructureRecord(row);
            if (row.getStatus() == RentalStatus.ACTIVE) active.insert(record);
            else completed.insert(record);
        }
        java.util.List<RentalRecord> ordered = new java.util.ArrayList<>();
        ordered.addAll(java.util.Arrays.asList(active.toArray()));
        ordered.addAll(java.util.Arrays.asList(completed.toArray()));
        RentalRecord[] chronological = ordered.toArray(RentalRecord[]::new);
        Sorting.sortRentalsByDate(chronological);
        // Newest first is a stack pop: push oldest to newest, then pop into the response.
        ArrayStack<RentalRecord> newestFirst = new ArrayStack<>(Math.max(1, chronological.length));
        for (RentalRecord record : chronological) newestFirst.push(record);
        ordered.clear();
        while (!newestFirst.isEmpty()) ordered.add(newestFirst.pop());
        return ordered.stream().map(record -> byId.get(record.getId()))
                .filter(java.util.Objects::nonNull)
                .map(r -> toResponse(r, snapshotFor(r)))
                .toList();
    }

    private RentalRecord toDataStructureRecord(Rental rental) {
        return new RentalRecord(rental.getId(), rental.getUser().getId(), rental.getPowerBank().getId(),
                rental.getPickupStation().getId(), 0,
                rental.getStartTime() == null ? null : rental.getStartTime().toString(),
                rental.getEndTime() == null ? null : rental.getEndTime().toString(),
                rental.getFinalCost() == null ? 0 : rental.getFinalCost().doubleValue());
    }

    @Transactional(readOnly = true)
    public RentalResponse get(long userId, long id) {
        Rental r = rentals.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RENTAL_NOT_FOUND", "Rental not found"));
        return toResponse(r, snapshotFor(r));
    }

    RentalPricingSnapshot snapshotFor(Rental r) {
        return snapshots.findByRentalId(r.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "SNAPSHOT_MISSING",
                        "Pricing record is missing for this rental"));
    }

    RentalResponse toResponse(Rental r, RentalPricingSnapshot snap) {
        boolean finished = r.getStatus() == RentalStatus.COMPLETED;
        long minutes = finished
                ? r.getDurationMinutes()
                : minutesBetween(r.getStartTime(), Instant.now());

        // An active rental has no return time yet, so the countdown runs to the hours bought.
        Instant plannedEnd = r.getEndTime() != null
                ? r.getEndTime()
                : (r.getPlannedMinutes() != null && r.getStartTime() != null
                        ? r.getStartTime().plus(Duration.ofMinutes(r.getPlannedMinutes()))
                        : null);
        Long lateMinutes = plannedEnd == null || finished
                ? 0L
                : Math.max(0L, Duration.between(plannedEnd, Instant.now()).toMinutes());
        int lateHoursCharged = 0;
        if (plannedEnd != null && !finished && com.powerbank.config.LateChargeSchema.ready) {
            try {
                Integer charged = jdbc.queryForObject(
                        "SELECT late_hours_charged FROM rentals WHERE id = ?", Integer.class, r.getId());
                lateHoursCharged = charged == null ? 0 : charged;
            } catch (Exception ignored) {
                lateHoursCharged = 0;
            }
        }

        // A wallet rental is bought in hours, so the figure shown while it runs is what was
        // paid up front plus the fee. Only a rental from before the wallet is billed per minute.
        BigDecimal rentalCost = r.getPrepaidAmount() != null
                ? PricingCalculator.money(r.getPrepaidAmount())
                : PricingCalculator.cost(snap.getBaseFee(), snap.getPricePerMinute(),
                        snap.getDailyMaxFee(), snap.getFreeMinutes(), minutes);
        BigDecimal reservationFee = PricingCalculator.money(r.getReservationFee());
        BigDecimal lateFee = PricingCalculator.money(r.getLateFee());
        // A running rental has already had its late hours taken from the wallet, and the page's
        // total has to show them as they are charged rather than only at the return.
        if (!finished && lateHoursCharged > 0) {
            BigDecimal chargedLate = PricingCalculator.money(
                    walletSettings.current().lateFeePerHour()
                            .multiply(BigDecimal.valueOf(lateHoursCharged)));
            if (lateFee.compareTo(chargedLate) < 0) lateFee = chargedLate;
        }
        BigDecimal cost = finished
                ? r.getFinalCost()
                : rentalCost.add(reservationFee).add(lateFee);

        Long returnId = null;
        String returnStatus = null;
        if (finished) {
            var rows = jdbc.query("SELECT id, status FROM returns WHERE rental_id = ? ORDER BY id DESC LIMIT 1",
                    (rs, i) -> new Object[] { rs.getLong("id"), rs.getString("status") }, r.getId());
            if (!rows.isEmpty()) {
                returnId = (Long) rows.get(0)[0];
                returnStatus = (String) rows.get(0)[1];
            }
        }

        return new RentalResponse(
                r.getId(), r.getReference(), r.getStatus().name(),
                r.getPickupStation().getName(), r.getPickupStation().getNameAr(),
                r.getPickupStation().getNameEn(),
                r.getPickupStation().getId(), r.getPowerBank().getSerialNumber(),
                snap.getPlanName(), snap.getPricePerMinute(), walletSettings.current().hourlyPrice(),
                r.getStartTime(), r.getEndTime(), minutes, cost, finished,
                rentalCost, reservationFee, lateFee, returnId, returnStatus, plannedEnd,
                r.getPlannedMinutes(), lateMinutes, lateHoursCharged);
    }

    /** Whole minutes, rounded up, with a minimum of one. */
    public static long minutesBetween(Instant from, Instant to) {
        long seconds = Math.max(0, Duration.between(from, to).getSeconds());
        return Math.max(1, (seconds + 59) / 60);
    }
}
