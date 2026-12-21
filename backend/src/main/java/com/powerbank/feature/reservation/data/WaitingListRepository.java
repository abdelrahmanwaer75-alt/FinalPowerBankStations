package com.powerbank.feature.reservation.data;

import com.powerbank.feature.reservation.data.WaitingListEntry;
import com.powerbank.feature.reservation.data.WaitingListStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WaitingListRepository extends JpaRepository<WaitingListEntry, Long> {
    Optional<WaitingListEntry> findByUserIdAndStationId(Long userId, Long stationId);
    @EntityGraph(attributePaths = "station")
    List<WaitingListEntry> findByUserIdOrderByCreatedAtDesc(Long userId);

    /** Unordered variants: the queue and the priority heap own the order. */
    List<WaitingListEntry> findByUserId(Long userId);

    List<WaitingListEntry> findByStatus(WaitingListStatus status);

    List<WaitingListEntry> findByStationIdAndStatus(Long stationId, WaitingListStatus status);

    List<WaitingListEntry> findByStationIdInAndStatusIn(java.util.Collection<Long> stationIds,
            java.util.Collection<WaitingListStatus> statuses);

    List<WaitingListEntry> findByStationIdAndStatusIn(Long stationId,
            java.util.Collection<WaitingListStatus> statuses);
    List<WaitingListEntry> findByStationIdAndStatusOrderByCreatedAtAsc(Long stationId, WaitingListStatus status);
    @EntityGraph(attributePaths = {"station", "user"})
    List<WaitingListEntry> findByStatusOrderByCreatedAtAsc(WaitingListStatus status);
    List<WaitingListEntry> findByStationIdAndStatusInOrderByCreatedAtAsc(
            Long stationId, Collection<WaitingListStatus> statuses);
    List<WaitingListEntry> findByStationIdInAndStatusInOrderByCreatedAtAsc(
            Collection<Long> stationIds, Collection<WaitingListStatus> statuses);
}
