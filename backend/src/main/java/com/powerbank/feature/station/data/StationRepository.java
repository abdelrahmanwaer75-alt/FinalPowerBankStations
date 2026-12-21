package com.powerbank.feature.station.data;

import com.powerbank.feature.station.data.Station;
import com.powerbank.feature.station.data.StationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StationRepository extends JpaRepository<Station, Long> {
    List<Station> findByStatusOrderByNameAsc(StationStatus status);

    /** Unordered: the ranking sort owns the order. */
    List<Station> findByStatus(StationStatus status);
}
