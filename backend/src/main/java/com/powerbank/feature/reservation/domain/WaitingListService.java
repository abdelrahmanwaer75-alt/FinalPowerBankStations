package com.powerbank.feature.reservation.domain;

import com.powerbank.feature.notification.domain.NotificationPort;
import com.powerbank.feature.reservation.presentation.WaitingListResponse;
import com.powerbank.entity.*;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.*;
import datastructure.bst.PowerBankBST;
import datastructure.hashtable.HashTable;
import datastructure.hashtable.LinearProbingHashTable;
import datastructure.models.WaitingRequest;
import datastructure.queue.GlobalWaitingQueue;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.powerbank.shared.Errors.conflict;
import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.station.data.StationStatus;
import com.powerbank.feature.station.data.PowerBankStatus;
import com.powerbank.feature.station.data.StationRepository;
import com.powerbank.feature.station.data.PowerBankRepository;
import com.powerbank.entity.UserAccount;
import com.powerbank.repository.UserAccountRepository;
import com.powerbank.feature.reservation.data.WaitingListEntry;
import com.powerbank.feature.reservation.data.WaitingListStatus;
import com.powerbank.feature.reservation.data.WaitingListRepository;
import com.powerbank.feature.reservation.data.ReservationRepository;
import com.powerbank.feature.reservation.presentation.WaitingListResponse;

@Service
@Transactional
public class WaitingListService {

    private static final Set<WaitingListStatus> OPEN = EnumSet.of(
            WaitingListStatus.WAITING, WaitingListStatus.NOTIFIED);

    private final WaitingListRepository entries;
    private final StationRepository stations;
    private final PowerBankRepository powerBanks;
    private final UserAccountRepository users;
    private final NotificationPort notifications;

    public WaitingListService(WaitingListRepository entries, StationRepository stations,
                              PowerBankRepository powerBanks, UserAccountRepository users,
                              NotificationPort notifications) {
        this.entries = entries;
        this.stations = stations;
        this.powerBanks = powerBanks;
        this.users = users;
        this.notifications = notifications;
    }

    public WaitingListResponse join(long userId, long stationId) {
        Station station = stations.findById(stationId)
                .filter(s -> s.getStatus() == StationStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "STATION_UNAVAILABLE",
                        "This station is not operating right now"));

        if (powerBanks.countByStationIdAndStatus(stationId, PowerBankStatus.AVAILABLE) > 0) {
            throw conflict("POWERBANKS_AVAILABLE_NOW", "A PowerBank is available at this station. Reserve it now instead of joining the waitlist.");
        }

        Instant now = Instant.now();
        WaitingListEntry entry = entries.findByUserIdAndStationId(userId, stationId).orElse(null);
        if (entry == null) {
            UserAccount user = users.findById(userId)
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "NOT_AUTHENTICATED", "Please sign in first"));
            entry = new WaitingListEntry(user, station, now);
        } else if (!OPEN.contains(entry.getStatus())) {
            entry.rejoin(now);
        }

        entry = entries.save(entry);
        return toResponse(entry);
    }

    @Transactional(readOnly = true)
    public List<WaitingListResponse> mine(long userId) {
        List<WaitingListEntry> mine = newestFirst(entries.findByUserId(userId)).stream()
                .filter(entry -> OPEN.contains(entry.getStatus()))
                .toList();
        if (mine.isEmpty()) return List.of();

        List<Long> stationIds = mine.stream().map(entry -> entry.getStation().getId()).distinct().toList();
        LinearProbingHashTable<Long, Integer> positions = new LinearProbingHashTable<>();
        if (mine.stream().anyMatch(entry -> entry.getStatus() == WaitingListStatus.WAITING)) {
            List<WaitingListEntry> queues = inArrivalOrder(entries.findByStationIdInAndStatusIn(stationIds, OPEN));
            LinearProbingHashTable<Long, Integer> stationPositions = new LinearProbingHashTable<>();
            for (WaitingListEntry queueEntry : queues) {
                Long stationId = queueEntry.getStation().getId();
                Integer seen = stationPositions.get(stationId);
                int position = (seen == null ? 1 : seen + 1);
                stationPositions.put(stationId, position);
                positions.put(queueEntry.getId(), position);
            }
        }
        return mine.stream().map(entry -> toResponse(entry, entry.getStatus() == WaitingListStatus.WAITING
                ? positions.get(entry.getId()) : null)).toList();
    }

    public WaitingListResponse leave(long userId, long entryId) {
        WaitingListEntry entry = entries.findById(entryId)
                .filter(item -> item.getUser().getId() == userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WAITLIST_ENTRY_NOT_FOUND", "Waitlist entry not found"));
        if (!OPEN.contains(entry.getStatus())) {
            throw conflict("WAITLIST_ENTRY_CLOSED", "This waitlist entry is already closed");
        }
        entry.setStatus(WaitingListStatus.CANCELLED);
        return toResponse(entry);
    }

    /** Promotes the oldest waiting customers when new stock reaches a station. */
    public void promoteForAvailableStock(long stationId, int newUnits) {
        if (newUnits <= 0) return;
        if (stations.findById(stationId).filter(s -> s.getStatus() == StationStatus.ACTIVE).isEmpty()) return;
        List<WaitingListEntry> notified = inArrivalOrder(entries
                .findByStationIdAndStatus(stationId, WaitingListStatus.NOTIFIED));
        List<com.powerbank.feature.station.data.PowerBank> available = powerBanks
                .findByStationIdAndStatus(stationId, PowerBankStatus.AVAILABLE);
        int unnotifiedSlots = Math.max(0, available.size() - notified.size());
        int promotionLimit = Math.min(unnotifiedSlots, newUnits);
        if (promotionLimit == 0) return;

        // Build the single project-wide FIFO queue, then scan it for the oldest request
        // eligible for each available device at this station.
        GlobalWaitingQueue queue = new GlobalWaitingQueue();
        HashTable<Long, WaitingListEntry> entriesById = new HashTable<>();
        for (WaitingListEntry entry : inArrivalOrder(entries.findByStatus(WaitingListStatus.WAITING))) {
            long id = entry.getId();
            queue.enqueue(new WaitingRequest(id, entry.getUser().getId(), entry.getStation().getId(),
                    entry.getCreatedAt().toString(), WaitingListStatus.WAITING.name()));
            entriesById.put(id, entry);
        }

        PowerBankBST inventory = new PowerBankBST();
        for (com.powerbank.feature.station.data.PowerBank bank : available) {
            inventory.insert(new datastructure.models.PowerBank(bank.getId(), bank.getStatus().name(), stationId));
        }
        int promoted = 0;
        for (datastructure.models.PowerBank bank : inventory.inOrderTraversal()) {
            if (promoted >= promotionLimit) break;
            WaitingRequest next = queue.findNextEligible(bank);
            if (next != null && queue.removeRequest(next.getRequestId())) {
                WaitingListEntry entry = entriesById.get(next.getRequestId());
                if (entry != null) {
                    entry.setStatus(WaitingListStatus.NOTIFIED);
                    notifications.notifyUser(entry.getUser().getId(), "A PowerBank is available",
                            "A PowerBank is now available at " + entry.getStation().getName()
                                    + ". Sign in and reserve it from the stations page.");
                    promoted++;
                }
            }
        }
    }

    /** Keeps notifications aligned with stock if a customer outside the queue takes a released unit. */
    public void reconcileAvailableStock(long stationId) {
        long available = powerBanks.countByStationIdAndStatus(stationId, PowerBankStatus.AVAILABLE);
        List<WaitingListEntry> notified = inArrivalOrder(entries
                .findByStationIdAndStatus(stationId, WaitingListStatus.NOTIFIED));
        int retained = (int) Math.min(available, notified.size());
        for (int i = retained; i < notified.size(); i++) {
            notified.get(i).setStatus(WaitingListStatus.WAITING);
        }
    }

    /** A customer who successfully reserves a device leaves their waitlist entry. */
    public void fulfill(long userId, long stationId) {
        entries.findByUserIdAndStationId(userId, stationId)
                .filter(entry -> OPEN.contains(entry.getStatus()))
                .ifPresent(entry -> entry.setStatus(WaitingListStatus.FULFILLED));
    }

    /** Arrival order owned by the structure: the priority heap pops the oldest request first. */
    private static List<WaitingListEntry> inArrivalOrder(List<WaitingListEntry> rows) {
        // PriorityHeap pops the greatest element, so "greatest" is defined as the request that
        // waited longest: the earliest createdAt ranks highest, and among equal times the lowest
        // id ranks highest, which is the order the old query gave.
        java.util.Comparator<java.time.Instant> byTime =
                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder());
        java.util.Comparator<WaitingListEntry> byArrival = (a, b) -> {
            int time = byTime.compare(a.getCreatedAt(), b.getCreatedAt());
            if (time != 0) return -time;
            return -Long.compare(a.getId(), b.getId());
        };
        datastructure.heap.PriorityHeap<WaitingListEntry> heap =
                new datastructure.heap.PriorityHeap<>(byArrival);
        for (WaitingListEntry row : rows) heap.insert(row);
        List<WaitingListEntry> ordered = new java.util.ArrayList<>(rows.size());
        while (!heap.isEmpty()) ordered.add(heap.poll());
        return ordered;
    }

    /** Newest first is a stack pop: push oldest to newest, then pop. */
    private static List<WaitingListEntry> newestFirst(List<WaitingListEntry> rows) {
        List<WaitingListEntry> oldestFirst = inArrivalOrder(rows);
        datastructure.stack.ArrayStack<WaitingListEntry> stack =
                new datastructure.stack.ArrayStack<>(Math.max(1, oldestFirst.size()));
        for (WaitingListEntry row : oldestFirst) stack.push(row);
        List<WaitingListEntry> out = new java.util.ArrayList<>(oldestFirst.size());
        while (!stack.isEmpty()) out.add(stack.pop());
        return out;
    }

    private WaitingListResponse toResponse(WaitingListEntry entry) {
        Integer position = null;
        if (entry.getStatus() == WaitingListStatus.WAITING) {
            List<WaitingListEntry> queue = inArrivalOrder(entries.findByStationIdAndStatusIn(
                    entry.getStation().getId(), OPEN));
            for (int i = 0; i < queue.size(); i++) {
                if (queue.get(i).getId().equals(entry.getId())) { position = i + 1; break; }
            }
        }
        return toResponse(entry, position);
    }

    private WaitingListResponse toResponse(WaitingListEntry entry, Integer position) {
        return new WaitingListResponse(entry.getId(), entry.getStation().getId(),
                entry.getStation().getName(), entry.getStation().getAddress(),
                entry.getStatus().name(), position, entry.getCreatedAt());
    }
}
