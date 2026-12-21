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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.powerbank.feature.admin.presentation.AdminReturnRow;
import com.powerbank.feature.returnflow.presentation.ImageResponse;
import com.powerbank.feature.returnflow.data.ImageOwnerType;
import com.powerbank.feature.returnflow.data.InspectionImage;
import com.powerbank.feature.admin.data.ManualReview;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.station.data.PowerBankStatus;
import com.powerbank.feature.returnflow.data.RentalReturn;
import com.powerbank.feature.returnflow.data.ReturnStatus;
import com.powerbank.feature.admin.data.ReviewDecision;
import com.powerbank.exception.ApiException;
import com.powerbank.feature.returnflow.data.InspectionImageRepository;
import com.powerbank.feature.admin.data.ManualReviewRepository;
import com.powerbank.feature.returnflow.data.RentalReturnRepository;
import com.powerbank.feature.reservation.domain.WaitingListService;
import com.powerbank.feature.notification.domain.NotificationService;
import com.powerbank.feature.returnflow.data.RentalReturn;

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

    public ReturnReviewService(RentalReturnRepository returns, ManualReviewRepository reviews,
                               InspectionImageRepository images, WaitingListService waitingList,
                               NotificationService notifications) {
        this.returns = returns;
        this.reviews = reviews;
        this.images = images;
        this.waitingList = waitingList;
        this.notifications = notifications;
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
        List<AdminReturnRow> rows = new ArrayList<>();
        while (!fifo.isEmpty()) {
            RentalReturn ret = fifo.dequeue();
            List<ImageResponse> imagesForReturn = imagesByReturn.get(ret.getId());
            rows.add(row(ret, imagesForReturn == null ? List.of() : imagesForReturn));
        }
        return rows;
    }

    public void approve(long reviewerId, long returnId, String notes) {
        RentalReturn ret = load(returnId);
        requireReviewable(ret);
        ret.setStatus(ReturnStatus.APPROVED);
        PowerBank bank = ret.getRental().getPowerBank();
        bank.setStatus(PowerBankStatus.AVAILABLE);
        if (bank.getStation() != null) waitingList.promoteForAvailableStock(bank.getStation().getId(), 1);
        reviews.save(new ManualReview(ret, reviewerId, ReviewDecision.APPROVED, notes));
        notifications.notifyUser(ret.getRental().getUser().getId(), "Return approved",
                "Your PowerBank return " + ret.getReference() + " was approved.");
    }

    /** The device is taken out of service until it is repaired. */
    public void reject(long reviewerId, long returnId, String reason) {
        RentalReturn ret = load(returnId);
        requireReviewable(ret);
        ret.setStatus(ReturnStatus.REJECTED);
        ret.getRental().getPowerBank().setStatus(PowerBankStatus.UNAVAILABLE);
        reviews.save(new ManualReview(ret, reviewerId, ReviewDecision.REJECTED, reason));
        notifications.notifyUser(ret.getRental().getUser().getId(), "Return needs attention",
                "Your PowerBank return " + ret.getReference() + " was rejected. Please contact support.");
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

    private AdminReturnRow row(RentalReturn r, List<ImageResponse> returnImages) {
        return new AdminReturnRow(
                r.getId(), r.getReference(), r.getStatus().name(), r.getRental().getId(),
                r.getRental().getPowerBank().getSerialNumber(), r.getReturnStation().getName(),
                r.getReturnedAt(), r.getFinalDurationMinutes(),
                r.getFinalCost() == null ? null : r.getFinalCost().toPlainString(),
                returnImages.size(), returnImages);
    }
}
