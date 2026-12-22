package com.powerbank.feature.reservation.domain;

import com.powerbank.feature.reservation.presentation.ReservationResponse;
import com.powerbank.feature.reservation.data.Reservation;
import com.powerbank.feature.reservation.data.ReservationStatus;
import com.powerbank.feature.reservation.data.WaitingListEntry;
import com.powerbank.feature.reservation.data.WaitingListStatus;
import com.powerbank.feature.reservation.data.ReservationRepository;
import com.powerbank.feature.reservation.data.WaitingListRepository;
import com.powerbank.exception.ApiException;
import com.powerbank.shared.Errors;
import com.powerbank.shared.References;
import datastructure.bst.PowerBankBST;
import datastructure.hashtable.HashTable;
import datastructure.queue.ReservationQueue;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.station.data.StationStatus;
import com.powerbank.feature.station.data.PowerBankStatus;
import com.powerbank.feature.station.data.StationRepository;
import com.powerbank.feature.station.data.PowerBankRepository;
import com.powerbank.feature.customer.data.UserAccount;
import com.powerbank.feature.customer.data.UserAccountRepository;
import com.powerbank.feature.wallet.domain.WalletSettings;
import com.powerbank.config.CancellationFeeSchema;
import com.powerbank.feature.wallet.domain.WalletService;
import com.powerbank.feature.rental.data.Rental;
import com.powerbank.feature.rental.data.RentalRepository;
import com.powerbank.feature.rental.data.RentalStatus;

@Service
@Transactional
public class ReservationService {

    public static final int HOLD_MINUTES = 15;
    static final int MIN_MINUTES = 5;
    static final int MAX_MINUTES = 120;
    private final ReservationRepository reservations;
    private final StationRepository stations;
    private final PowerBankRepository powerBanks;
    private final UserAccountRepository users;
    private final WaitingListService waitingList;
    private final RentalRepository rentals;
    private final WalletService wallet;
    private final WalletSettings walletSettings;
    private final com.powerbank.feature.notification.domain.NotificationPort notifications;
    private final com.powerbank.feature.admin.domain.AuditService audit;
    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(ReservationService.class);

    public ReservationService(ReservationRepository reservations, StationRepository stations,
                              PowerBankRepository powerBanks,
                              UserAccountRepository users, WaitingListService waitingList,
                              RentalRepository rentals, WalletService wallet, WalletSettings walletSettings,
                         com.powerbank.feature.notification.domain.NotificationPort notifications,
                         com.powerbank.feature.admin.domain.AuditService audit) {
        this.reservations = reservations;
        this.stations = stations;
        this.powerBanks = powerBanks;
        this.users = users;
        this.waitingList = waitingList;
        this.rentals = rentals;
        this.wallet = wallet;
        this.walletSettings = walletSettings;
        this.notifications = notifications;
        this.audit = audit;
    }

    public ReservationResponse create(long userId, long stationId, int durationMinutes) {
        if (durationMinutes < MIN_MINUTES || durationMinutes > MAX_MINUTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DURATION",
                    "Choose between " + MIN_MINUTES + " and " + MAX_MINUTES + " minutes");
        }
        // Every customer's due hold is released first: a hold left behind by someone else still
        // occupies the unique open-reservation slot on that device and would fail the insert below.
        expireAllDue();
        closeFinishedReservations();
        expireDueFor(userId);

        UserAccount user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "NOT_AUTHENTICATED", "Please sign in first"));

        // Money first: a hold costs the reserve fee, and nobody reserves with an empty wallet.
        WalletSettings.Settings money = walletSettings.current();
        BigDecimal owed = wallet.outstanding(userId);
        if (owed.signum() > 0) {
            throw Errors.conflict("OUTSTANDING_BALANCE",
                    "You still owe EGP " + owed.toPlainString()
                            + " from an earlier rental. Settle it in your wallet, then reserve.");
        }
        // While the wallet is switched off nobody has a balance to check: reserving works as before.
        if (walletSettings.enabled()) {
            BigDecimal needed = walletSettings.requiredToReserve();
            if (wallet.balance(userId).compareTo(needed) < 0) {
                throw Errors.conflict("INSUFFICIENT_BALANCE",
                        "Your wallet needs at least EGP " + needed.toPlainString()
                                + " before you can reserve. Top up in your wallet, then try again.");
            }
        }

        Station station = stations.findById(stationId)
                .filter(s -> s.getStatus() == StationStatus.ACTIVE)
                .orElseThrow(() -> Errors.conflict("STATION_UNAVAILABLE", "This station is not operating right now"));

        // The row is locked here, so two customers cannot take the same device.
        List<PowerBank> availableBanks = powerBanks
                .findByStationIdAndStatus(stationId, PowerBankStatus.AVAILABLE);
        // A device can show AVAILABLE while an open reservation still points at it; skip those.
        if (!availableBanks.isEmpty()) {
            HashTable<Long, Boolean> heldBankIds = new HashTable<>();
            reservations.findByStatusInAndPowerBankIdIn(OPEN_STATUSES,
                            availableBanks.stream().map(PowerBank::getId).toList())
                    .forEach(r -> {
                        if (r.getPowerBank() != null) heldBankIds.put(r.getPowerBank().getId(), Boolean.TRUE);
                    });
            if (!heldBankIds.isEmpty()) {
                availableBanks = availableBanks.stream()
                        .filter(b -> !heldBankIds.containsKey(b.getId()))
                        .toList();
            }
        }
        PowerBankBST inventory = new PowerBankBST();
        for (PowerBank candidate : availableBanks) {
            inventory.insert(new datastructure.models.PowerBank(candidate.getId(),
                    candidate.getStatus().name(), candidate.getStation().getId()));
        }
        datastructure.models.PowerBank selected = inventory.findAvailable(stationId);
        PowerBank bank = selected == null ? null : availableBanks.stream()
                .filter(candidate -> candidate.getId().equals(selected.getId()))
                .findFirst().orElse(null);
        if (bank == null) {
            throw Errors.conflict("NO_POWER_BANK_AVAILABLE", "No PowerBank is available at this station");
        }

        bank.setStatus(PowerBankStatus.RESERVED);

        Instant now = Instant.now();
        Reservation reservation = new Reservation(
                References.of("RSV"), user, station, bank, durationMinutes, now.plus(Duration.ofMinutes(durationMinutes)));
        reservations.save(reservation);
        // One customer, one live reservation. The new one is saved first, so a failure
        // above leaves the hold he already had untouched; only then does the hold it
        // replaces go, with its fee back, so the old card cannot linger beside the new.
        releaseEarlierHolds(userId, reservation.getId());
        if (walletSettings.enabled() && money.reserveFee().signum() > 0) {
            wallet.debit(userId, money.reserveFee(), WalletService.RESERVATION_FEE, null, reservation.getId(),
                    null, "Reservation fee for " + reservation.getReference(), null);
        }
        waitingList.fulfill(userId, stationId);
        waitingList.reconcileAvailableStock(stationId);
        return toResponse(reservation);
    }

    /** The customer's current hold, if any. Expired holds are released first. */
    public java.util.List<ReservationResponse> activeHolds(long userId) {
        expireDueFor(userId);
        List<Reservation> holds = reservations.findByUserIdAndStatusIn(userId,
                java.util.List.of(ReservationStatus.PENDING));
        HashTable<Long, Reservation> byId = new HashTable<>();
        datastructure.models.Reservation[] records = new datastructure.models.Reservation[holds.size()];
        int at = 0;
        for (Reservation hold : holds) {
            byId.put(hold.getId(), hold);
            records[at++] = new datastructure.models.Reservation(hold.getId(), userId,
                    hold.getStation().getId(), hold.getPowerBank() == null ? -1 : hold.getPowerBank().getId(),
                    hold.getCreatedAt() == null ? "" : hold.getCreatedAt().toString(), hold.getStatus().name());
        }
        // The order comes from the dates, not from the order the database returned the rows
        // in: sorted oldest first, then walked backwards so the page's first row is the
        // newest hold, which is the one the customer is on.
        datastructure.sorting.Sorting.sortReservationsByDate(records);
        java.util.List<ReservationResponse> newestFirst = new java.util.ArrayList<>(records.length);
        for (int i = records.length - 1; i >= 0; i--) {
            Reservation hold = byId.get(records[i].getId());
            if (hold != null) newestFirst.add(toResponse(hold));
        }
        return newestFirst;
    }

    public ReservationResponse get(long userId, long id) {
        Reservation r = ownedOrNotFound(userId, id);
        expireIfDue(r);
        return toResponse(r);
    }

    public ReservationResponse cancel(long userId, long id) {
        Reservation r = ownedOrNotFound(userId, id);
        if (r.getStatus() != ReservationStatus.PENDING && r.getStatus() != ReservationStatus.CONFIRMED) {
            throw Errors.conflict("RESERVATION_NOT_CANCELLABLE", "Only a held reservation can be cancelled");
        }
        r.setStatus(ReservationStatus.CANCELLED);
        r.setCancelledAt(Instant.now());
        releaseBank(r);
        chargeCancelFee(r, "Gave up the hold");
        wallet.refundReservationFee(userId, r.getId());
        return toResponse(r);
    }

    /** Runs every minute. Holds that passed their expiry go back to the pool. */
    @Scheduled(fixedDelayString = "PT1M")
    public void expireAllDue() {
        for (Reservation r : reservations.findByStatusAndExpiresAtBefore(ReservationStatus.PENDING, Instant.now())) {
            expire(r);
        }
    }

    /** The database keeps one open reservation per device, so these are the states that occupy it. */
    static final java.util.List<ReservationStatus> OPEN_STATUSES = java.util.List.of(
            ReservationStatus.PENDING, ReservationStatus.CONFIRMED, ReservationStatus.ACTIVE);

    /**
     * A reservation that was used for a rental stays open until something closes it, and the
     * unique open-device key then blocks that device forever. Close the ones whose rental is done.
     */
    private void closeFinishedReservations() {
        for (ReservationStatus status : java.util.List.of(ReservationStatus.CONFIRMED, ReservationStatus.ACTIVE)) {
            for (Reservation r : reservations.findByStatus(status)) {
                Rental rental = rentals.findByReservationId(r.getId()).orElse(null);
                if (rental == null || rental.getStatus() != RentalStatus.ACTIVE) {
                    r.setStatus(ReservationStatus.CANCELLED);
                    r.setCancelledAt(Instant.now());
                }
            }
        }
    }

    /** Gives up every hold this customer still has, the same way cancelling one does. */
    private void releaseEarlierHolds(long userId, long keepId) {
        for (Reservation held : reservations.findByUserIdAndStatusIn(userId,
                java.util.List.of(ReservationStatus.PENDING))) {
            if (held.getId() == keepId) continue;
            held.setStatus(ReservationStatus.CANCELLED);
            held.setCancelledAt(Instant.now());
            releaseBank(held);
            wallet.refundReservationFee(userId, held.getId());
        }
    }

    private void expireDueFor(long userId) {
        for (Reservation r : reservations.findByUserIdAndStatusAndExpiresAtBefore(
                userId, ReservationStatus.PENDING, Instant.now())) {
            expire(r);
        }
    }

    private void expireIfDue(Reservation r) {
        if (r.getStatus() == ReservationStatus.PENDING && r.getExpiresAt().isBefore(Instant.now())) {
            expire(r);
        }
    }

    private void expire(Reservation r) {
        r.setStatus(ReservationStatus.EXPIRED);
        releaseBank(r);
        chargeCancelFee(r, "Never collected the hold");
        if (r.getUser() != null) {
            wallet.refundReservationFee(r.getUser().getId(), r.getId());
        }
    }

    /**
     * The owner's fee for giving up a hold or never collecting it. It is taken once per hold:
     * a hold that already carries an amount is never charged again, whichever path got here.
     * The wallet covers what it can and the rest is owed, exactly like a late hour, so a hold
     * with an empty wallet is not silently free. A hold given up inside the grace period costs
     * nothing, which is what makes the setting harmless at its default of zero.
     */
    void chargeCancelFee(Reservation r, String why) {
        if (!CancellationFeeSchema.ready || r.getUser() == null) return;
        if (r.getCancelFeeAmount() != null) return;
        java.math.BigDecimal fee = walletSettings.current().cancelFee();
        if (fee.signum() <= 0) {
            r.chargeCancelFee(java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO);
            return;
        }
        int graceMinutes = walletSettings.current().cancelGraceMinutes();
        if (graceMinutes > 0 && r.getCreatedAt() != null
                && java.time.Duration.between(r.getCreatedAt(), Instant.now()).toMinutes() < graceMinutes) {
            r.chargeCancelFee(java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO);
            return;
        }
        long userId = r.getUser().getId();
        java.math.BigDecimal taken = java.math.BigDecimal.ZERO;
        try {
            taken = wallet.chargeUpTo(userId, fee, WalletService.CANCELLATION, null,
                    why + " (" + r.getReference() + ")");
        } catch (RuntimeException error) {
            log.warn("Could not take the cancellation fee for hold {}: {}", r.getId(), error.getMessage());
        }
        java.math.BigDecimal unpaid = fee.subtract(taken);
        r.chargeCancelFee(fee, unpaid);
        try {
            audit.success(userId, "RESERVATION_CANCEL_FEE", "reservation", r.getId(),
                    "{\"amount\":\"" + fee.toPlainString() + "\",\"taken\":\"" + taken.toPlainString()
                            + "\",\"unpaid\":\"" + unpaid.toPlainString() + "\",\"reason\":\"" + why + "\"}");
        } catch (RuntimeException ignored) {
            // The fee stands even if the log write fails.
        }
        try {
            notifications.notifyUser(userId, "غرامة إلغاء الحجز",
                    "تم خصم " + fee.toPlainString() + " جنيه على الحجز " + r.getReference()
                            + (unpaid.signum() > 0
                                    ? ". وفاضل " + unpaid.toPlainString() + " جنيه مستحقة." : "."));
        } catch (RuntimeException ignored) {
            // A missing notice must never stop the fee.
        }
    }

    private void releaseBank(Reservation r) {
        PowerBank bank = r.getPowerBank();
        if (bank != null && bank.getStatus() == PowerBankStatus.RESERVED) {
            bank.setStatus(PowerBankStatus.AVAILABLE);
            if (bank.getStation() != null) waitingList.promoteForAvailableStock(bank.getStation().getId(), 1);
        }
    }

    private Reservation ownedOrNotFound(long userId, long id) {
        // Returns 404 for other people's reservations too, so ids cannot be probed.
        return reservations.findById(id)
                .filter(r -> r.getUser().getId() == userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND", "Reservation not found"));
    }

    private ReservationResponse toResponse(Reservation r) {
        return new ReservationResponse(
                r.getId(), r.getReference(), r.getStatus().name(),
                r.getStation().getId(), r.getStation().getName(),
                r.getStation().getNameAr(), r.getStation().getNameEn(), r.getStation().getAddress(),
                r.getStation().getAddressAr(), r.getStation().getAddressEn(),
                r.getPowerBank() == null ? null : r.getPowerBank().getSerialNumber(),
                r.getDurationMinutes(), r.getExpiresAt(),
                r.getCancelFeeAmount(), r.getCancelFeeUnpaid());
    }

}
