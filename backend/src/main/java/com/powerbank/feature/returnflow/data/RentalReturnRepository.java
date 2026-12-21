package com.powerbank.feature.returnflow.data;

import com.powerbank.feature.returnflow.data.RentalReturn;
import com.powerbank.feature.returnflow.data.ReturnStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RentalReturnRepository extends JpaRepository<RentalReturn, Long> {
    Optional<RentalReturn> findByIdAndRentalUserId(Long id, Long userId);
    @EntityGraph(attributePaths = {"rental", "rental.powerBank", "returnStation"})
    List<RentalReturn> findByStatusOrderByReturnedAtAsc(ReturnStatus status);

    /** Unordered: the priority heap puts the review queue in arrival order. */
    List<RentalReturn> findByStatus(ReturnStatus status);

    List<RentalReturn> findByStatusInOrderByReturnedAtAsc(java.util.Collection<ReturnStatus> statuses);
}
