package com.powerbank.feature.rental.data;

import com.powerbank.feature.rental.data.Rental;
import com.powerbank.feature.rental.data.RentalStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RentalRepository extends JpaRepository<Rental, Long> {
    boolean existsByUserIdAndStatus(Long userId, RentalStatus status);
    List<Rental> findByUserIdAndStatusOrderByStartTimeDesc(Long userId, RentalStatus status);
    List<Rental> findByUserIdOrderByStartTimeDesc(Long userId);

    /** Unordered: the service sorts through the course sorting code. */
    List<Rental> findByUserId(Long userId);

    List<Rental> findByUserIdAndStatus(Long userId, RentalStatus status);
    Optional<Rental> findByIdAndUserId(Long id, Long userId);
    Optional<Rental> findByReservationId(Long reservationId);
}
