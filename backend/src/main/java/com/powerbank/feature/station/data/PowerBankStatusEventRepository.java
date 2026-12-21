package com.powerbank.feature.station.data;

import com.powerbank.feature.station.data.PowerBankStatusEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PowerBankStatusEventRepository extends JpaRepository<PowerBankStatusEvent, Long> {
    List<PowerBankStatusEvent> findAllByOrderByChangedAtDescIdDesc();

    /** The newest events only: the whole table is one row per unit and never fits a screen. */
    List<PowerBankStatusEvent> findTop200ByOrderByChangedAtDescIdDesc();
    List<PowerBankStatusEvent> findByPowerBankIdOrderByChangedAtAscIdAsc(Long powerBankId);

    /** Unordered: StatusHistoryList keeps the date order. */
    List<PowerBankStatusEvent> findByPowerBankId(Long powerBankId);
}
