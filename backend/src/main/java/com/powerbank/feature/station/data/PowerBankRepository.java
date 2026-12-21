package com.powerbank.feature.station.data;

import com.powerbank.feature.station.data.PowerBank;
import com.powerbank.feature.station.data.PowerBankStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PowerBankRepository extends JpaRepository<PowerBank, Long> {

    /** Loads the station used by the inventory response in the same database round trip. */
    @Query("select p from PowerBank p left join fetch p.station")
    List<PowerBank> findAllWithStation();

    long countByStationIdAndStatus(Long stationId, PowerBankStatus status);

    /** Every unit a station holds, whatever its state, for capacity checks. */
    long countByStationId(Long stationId);

    /** Locks the row so two customers cannot reserve the same device at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PowerBank> findFirstByStationIdAndStatusOrderBySerialNumberAsc(Long stationId, PowerBankStatus status);

    /** Locks available rows before the inventory BST selects a unit. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<PowerBank> findByStationIdAndStatusOrderByIdAsc(Long stationId, PowerBankStatus status);

    /** Unordered: the binary search tree picks the lowest id. */
    List<PowerBank> findByStationIdAndStatus(Long stationId, PowerBankStatus status);

    List<PowerBank> findByStationId(Long stationId);

    @Query("select p.station.id, count(p) from PowerBank p where p.status = :status group by p.station.id")
    List<Object[]> countAvailableGroupedByStation(@Param("status") PowerBankStatus status);

    /** Availability and docked stock for every station in one round trip. */
    @Query("select p.station.id, " +
            "sum(case when p.status = :available then 1 else 0 end), " +
            "sum(case when p.status in :docked then 1 else 0 end) " +
            "from PowerBank p where p.station is not null group by p.station.id")
    List<Object[]> countStationStockGrouped(@Param("available") PowerBankStatus available,
                                            @Param("docked") Collection<PowerBankStatus> docked);

    /** Devices physically docked at a station. They count against the station's capacity. */
    @Query("select count(p) from PowerBank p where p.station.id = :stationId and p.status in :statuses")
    long countDockedAt(@Param("stationId") Long stationId, @Param("statuses") Collection<PowerBankStatus> statuses);
}
