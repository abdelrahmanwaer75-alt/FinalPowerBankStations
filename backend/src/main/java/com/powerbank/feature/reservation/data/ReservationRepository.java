package com.powerbank.feature.reservation.data;

import com.powerbank.feature.reservation.data.Reservation;
import com.powerbank.feature.reservation.data.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    Optional<Reservation> findByReference(String reference);
    boolean existsByUserIdAndStatusIn(Long userId, Collection<ReservationStatus> statuses);
    List<Reservation> findByUserIdAndStatusIn(Long userId, Collection<ReservationStatus> statuses);
        List<Reservation> findByStatusAndExpiresAtBefore(ReservationStatus status, Instant before);
    List<Reservation> findByStatusInAndPowerBankIdIn(Collection<ReservationStatus> statuses, Collection<Long> powerBankIds);
    List<Reservation> findByStatus(ReservationStatus status);
    List<Reservation> findByPowerBankIdAndStatus(Long powerBankId, ReservationStatus status);
    List<Reservation> findByUserIdAndStatusAndExpiresAtBefore(Long userId, ReservationStatus status, Instant before);
}
