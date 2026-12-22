package com.powerbank.feature.admin.domain;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import datastructure.hashtable.HashTable;
import datastructure.queue.LinkedQueue;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.powerbank.config.CrackMeasureSchema;
import com.powerbank.config.ReturnMoneySchema;
import com.powerbank.feature.admin.presentation.AdminReturnRow;
import com.powerbank.feature.returnflow.presentation.ImageResponse;
import com.powerbank.feature.returnflow.data.ImageOwnerType;
import com.powerbank.feature.returnflow.data.InspectionImage;
import com.powerbank.feature.admin.data.ManualReview;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.station.data.PowerBankStatus;
import com.powerbank.feature.returnflow.data.RentalReturn;
import com.powerbank.feature.wallet.domain.WalletService;
import com.powerbank.feature.wallet.domain.WalletSettings;
import com.powerbank.feature.returnflow.data.ReturnStatus;
import com.powerbank.feature.admin.data.ReviewDecision;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.returnflow.data.InspectionImageRepository;
import com.powerbank.feature.admin.data.ManualReviewRepository;
import com.powerbank.feature.returnflow.data.RentalReturnRepository;
import com.powerbank.feature.reservation.domain.WaitingListService;
import com.powerbank.feature.notification.domain.NotificationService;
import com.powerbank.feature.returnflow.data.RentalReturn;
import com.powerbank.feature.wallet.domain.WalletService;
import com.powerbank.feature.wallet.domain.WalletSettings;

/** Staff decisions on returns. Only an approved return makes its PowerBank available again. */
@Service
@Transactional
public class ReturnReviewService {

    /** A return waiting for a photo still needs a person: the customer may never send one. */
    static final Set<ReturnStatus> REVIEWABLE = EnumSet.of(
            ReturnStatus.AWAITING_PHOTOS, ReturnStatus.PENDING_REVIEW, ReturnStatus.REQUIRES_MANUAL_REVIEW);

    /** Everything that is still waiting on a staff decision, photo or no photo. */
    static final List<ReturnStatus> OPEN = List.of(
            ReturnStatus.AWAITING_PHOTOS, ReturnStatus.PENDING_REVIEW, ReturnStatus.REQUIRES_MANUAL_REVIEW);

    private final RentalReturnRepository returns;
    private final ManualReviewRepository reviews;
    private final InspectionImageRepository images;
    private final WaitingListService waitingList;
    private final NotificationService notifications;
    private final WalletService wallet;
    private final WalletSettings walletSettings;
    private final JdbcTemplate jdbc;

    public ReturnReviewService(RentalReturnRepository returns, ManualReviewRepository reviews,
                               InspectionImageRepository images, WaitingListService waitingList,
                               NotificationService notifications, WalletService wallet,
                               WalletSettings walletSettings, JdbcTemplate jdbc) {
        this.returns = returns;
        this.reviews = reviews;
        this.images = images;
        this.waitingList = waitingList;
        this.notifications = notifications;
        this.wallet = wallet;
        this.walletSettings = walletSettings;
        this.jdbc = jdbc;
    }

    /** Arrival order owned by the structure: the priority heap pops the return that waited longest. */
    private static List<RentalReturn> inArrivalOrder(List<RentalReturn> rows) {
        // PriorityHeap pops the greatest element, so "greatest" is defined as the return that
        // waited longest: the earliest returnedAt ranks highest, and among equal times the
        // lowest id ranks highest, which is the order the old query gave.
        java.util.Comparator<java.time.Instant> byTime =
                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder());
        java.util.Comparator<RentalReturn> byArrival = (a, b) -> {
            int time = byTime.compare(a.getReturnedAt(), b.getReturnedAt());
            if (time != 0) return -time;
            return -Long.compare(a.getId(), b.getId());
        };
        datastructure.heap.PriorityHeap<RentalReturn> heap = new datastructure.heap.PriorityHeap<>(byArrival);
        for (RentalReturn row : rows) heap.insert(row);
        List<RentalReturn> ordered = new ArrayList<>(rows.size());
        while (!heap.isEmpty()) ordered.add(heap.poll());
        return ordered;
    }

    @Transactional(readOnly = true)
    public List<AdminReturnRow> queue(ReturnStatus status) {
        // No status means the whole open queue: a return the customer never sent a
        // photo for used to be invisible here and stuck for good.
        List<RentalReturn> queue = inArrivalOrder(status == null
                ? returns.findByStatusInOrderByReturnedAtAsc(OPEN)
                : returns.findByStatus(status));
        if (queue.isEmpty()) return List.of();

        List<Long> returnIds = queue.stream().map(RentalReturn::getId).toList();
        HashTable<Long, List<ImageResponse>> imagesByReturn = new HashTable<>();
        for (InspectionImage image : images.findByOwnerTypeAndOwnerIdInOrderByOwnerIdAscIdAsc(
                ImageOwnerType.RETURN, returnIds)) {
            List<ImageResponse> bucket = imagesByReturn.get(image.getOwnerId());
            if (bucket == null) {
                bucket = new ArrayList<>();
                imagesByReturn.put(image.getOwnerId(), bucket);
            }
            bucket.add(new ImageResponse(image.getId(), image.getOriginalName(),
                    image.getMimeType(), image.getFileSize()));
        }
        // The staff queue is FIFO: the return that has waited longest is reviewed first.
        LinkedQueue<RentalReturn> fifo = new LinkedQueue<>();
        for (RentalReturn ret : queue) fifo.enqueue(ret);
        java.util.Map<Long, CrackCheck> checks = crackChecks(returnIds);
        List<AdminReturnRow> rows = new ArrayList<>();
        while (!fifo.isEmpty()) {
            RentalReturn ret = fifo.dequeue();
            List<ImageResponse> imagesForReturn = imagesByReturn.get(ret.getId());
            rows.add(row(ret, imagesForReturn == null ? List.of() : imagesForReturn, checks.get(ret.getId())));
        }
        return rows;
    }

    /** What the browser measured on this return, and what the last complaint for the same unit measured. */
    record CrackCheck(Double percent, Integer regions, Double previousPercent) {}

    private java.util.Map<Long, CrackCheck> crackChecks(List<Long> returnIds) {
        if (returnIds.isEmpty() || !CrackMeasureSchema.ready) return java.util.Map.of();
        String placeholders = String.join(",", java.util.Collections.nCopies(returnIds.size(), "?"));
        java.util.Map<Long, CrackCheck> found = new java.util.HashMap<>();
        try {
            jdbc.query("SELECT r.id AS return_id, r.crack_percent, r.crack_regions, "
                            + "(SELECT MAX(m.crack_percent) FROM maintenance_requests m "
                            + "WHERE m.powerbank_id = rt.powerbank_id AND m.crack_percent IS NOT NULL) AS previous_percent "
                            + "FROM returns r JOIN rentals rt ON rt.id = r.rental_id WHERE r.id IN (" + placeholders + ")",
                    rs -> {
                        Object percent = rs.getObject("crack_percent");
                        Object regions = rs.getObject("crack_regions");
                        Object previous = rs.getObject("previous_percent");
                        found.put(rs.getLong("return_id"), new CrackCheck(
                                percent instanceof Number p ? p.doubleValue() : null,
                                regions instanceof Number n ? n.intValue() : null,
                                previous instanceof Number q ? q.doubleValue() : null));
                    },
                    returnIds.toArray());
        } catch (Exception e) {
            return java.util.Map.of();
        }
        return found;
    }

    public void approve(long reviewerId, long returnId, String notes) {
        RentalReturn ret = load(returnId);
        requireReviewable(ret);
        settleOnApproval(ret);
        ret.setStatus(ReturnStatus.APPROVED);
        PowerBank bank = ret.getRental().getPowerBank();
        bank.setStatus(PowerBankStatus.AVAILABLE);
        if (bank.getStation() != null) waitingList.promoteForAvailableStock(bank.getStation().getId(), 1);
        reviews.save(new ManualReview(ret, reviewerId, ReviewDecision.APPROVED, notes));
        notifications.notifyUser(ret.getRental().getUser().getId(), "تم قبول الإرجاع",
                "تم قبول إرجاع الباور بانك " + ret.getReference() + ".");
    }

    /** The most a single rejection may take; a typo should not wipe a wallet out. */
    static final java.math.BigDecimal MAX_REJECTION_FEE = new java.math.BigDecimal("100000.00");

    /** The device is taken out of service until it is repaired. */
    public void reject(long reviewerId, long returnId, String reason) {
        reject(reviewerId, returnId, reason, null);
    }

    /**
     * A rejected return takes the time it still owed, then the damage fee the person who
     * rejected it typed in place of the flat one in the settings. The typed fee is taken in
     * full even when the wallet cannot cover it, because a person decided it: the balance is
     * left negative and the customer can see the amount and the reason on the return.
     */
    public void reject(long reviewerId, long returnId, String reason, java.math.BigDecimal amount) {
        RentalReturn ret = load(returnId);
        requireReviewable(ret);
        java.math.BigDecimal fee = amount == null ? java.math.BigDecimal.ZERO : WalletService.money(amount);
        if (fee.signum() < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT",
                    "The amount to take has to be zero or more.");
        }
        if (fee.compareTo(MAX_REJECTION_FEE) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AMOUNT_TOO_LARGE",
                    "The most a rejection can take is EGP " + MAX_REJECTION_FEE.toPlainString() + ".");
        }
        settleOnRejection(ret, fee);
        ret.setStatus(ReturnStatus.REJECTED);
        ret.getRental().getPowerBank().setStatus(PowerBankStatus.UNAVAILABLE);
        if (ReturnMoneySchema.ready) ret.reject(fee, reason);
        reviews.save(new ManualReview(ret, reviewerId, ReviewDecision.REJECTED, reason, fee));
        String money = fee.signum() > 0
                ? " تم خصم " + fee.toPlainString() + " جنيه من محفظتك."
                : "";
        String why = reason == null || reason.isBlank() ? "" : " السبب: " + reason;
        notifications.notifyUser(ret.getRental().getUser().getId(), "إرجاع مرفوض",
                "تم رفض إرجاع الباور بانك " + ret.getReference() + "." + why + money
                        + " كلّم الدعم لو محتاج توضيح.");
    }

    /**
     * The money a return was holding reaches the wallet now: the time it still owed is
     * taken, and the unused hours come back. Anything the wallet cannot cover stays owed
     * on the rental, which is what stops the next rental until it is paid.
     */
    void settleOnApproval(RentalReturn ret) {
        var rental = ret.getRental();
        long userId = rental.getUser().getId();
        java.math.BigDecimal owed = ret.getHeldCharge() == null ? java.math.BigDecimal.ZERO : ret.getHeldCharge();
        java.math.BigDecimal back = ret.getHeldRefund() == null ? java.math.BigDecimal.ZERO : ret.getHeldRefund();
        if (owed.signum() > 0) {
            java.math.BigDecimal taken = wallet.chargeUpTo(userId, owed, WalletService.RENTAL_SETTLEMENT,
                    rental.getId(), "Settled when the return was approved");
            rental.setOutstandingAmount(owed.subtract(taken));
        }
        if (back.signum() > 0) {
            WalletSettings.Settings money = walletSettings.current();
            wallet.refundPrepaid(userId, rental.getId(), back,
                    "Unused hours refunded (" + money.earlyReturnFeePercent().stripTrailingZeros().toPlainString()
                            + "% kept)");
        }
    }

    /**
     * A rejected return keeps the refund and pays for the damage. The time it still owed is
     * taken first, then the damage fee the owner set; whatever the wallet cannot cover stays
     * owed on the rental rather than pushing the balance below zero.
     */
    void settleOnRejection(RentalReturn ret) {
        settleOnRejection(ret, walletSettings.current().damageFee());
    }

    /**
     * The time still owed is taken first, up to what the wallet holds. Then the damage fee:
     * when it is the flat fee from the settings it is taken up to the balance and the rest is
     * owed on the rental; when a person typed it, it is taken in full and the balance may go
     * negative, which is what they asked for when they set the amount.
     */
    void settleOnRejection(RentalReturn ret, java.math.BigDecimal damage) {
        var rental = ret.getRental();
        long userId = rental.getUser().getId();
        java.math.BigDecimal owed = ret.getHeldCharge() == null ? java.math.BigDecimal.ZERO : ret.getHeldCharge();
        java.math.BigDecimal unpaid = java.math.BigDecimal.ZERO;
        if (owed.signum() > 0) {
            unpaid = unpaid.add(owed.subtract(wallet.chargeUpTo(userId, owed, WalletService.RENTAL_SETTLEMENT,
                    rental.getId(), "Settled on a rejected return")));
        }
        java.math.BigDecimal fee = damage == null ? java.math.BigDecimal.ZERO : WalletService.money(damage);
        if (fee.signum() > 0) {
            wallet.chargeBelowZero(userId, fee, WalletService.DAMAGE, rental.getId(),
                    "Damage charge for " + ret.getReference(), null);
        }
        rental.setOutstandingAmount(unpaid);
    }

    /** Keeps the device out of the pool until a person has looked at the photos. */
    public void requestManualReview(long reviewerId, long returnId, String notes) {
        RentalReturn ret = load(returnId);
        requireReviewable(ret);
        ret.setStatus(ReturnStatus.REQUIRES_MANUAL_REVIEW);
        reviews.save(new ManualReview(ret, reviewerId, ReviewDecision.MANUAL_REVIEW, notes));
    }

    private RentalReturn load(long id) {
        return returns.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RETURN_NOT_FOUND", "Return not found"));
    }

    private void requireReviewable(RentalReturn ret) {
        if (!REVIEWABLE.contains(ret.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "RETURN_NOT_REVIEWABLE",
                    "This return has already been decided");
        }
    }

    private AdminReturnRow row(RentalReturn r, List<ImageResponse> returnImages, CrackCheck check) {
        return new AdminReturnRow(
                r.getId(), r.getReference(), r.getStatus().name(), r.getRental().getId(),
                r.getRental().getPowerBank().getSerialNumber(), r.getReturnStation().getName(),
                r.getReturnedAt(), r.getFinalDurationMinutes(),
                r.getFinalCost() == null ? null : r.getFinalCost().toPlainString(),
                returnImages.size(), returnImages,
                check == null ? null : check.percent(),
                check == null ? null : check.regions(),
                check == null ? null : check.previousPercent(),
                r.getRejectionAmount(), r.getRejectionReason());
    }
}
