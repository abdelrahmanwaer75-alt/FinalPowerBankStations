package com.powerbank.feature.returnflow.data;

import com.powerbank.feature.returnflow.data.ImageOwnerType;
import com.powerbank.feature.returnflow.data.InspectionImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InspectionImageRepository extends JpaRepository<InspectionImage, Long> {
    List<InspectionImage> findByOwnerTypeAndOwnerIdOrderByIdAsc(ImageOwnerType type, Long ownerId);
    List<InspectionImage> findByOwnerTypeAndOwnerIdInOrderByOwnerIdAscIdAsc(
            ImageOwnerType type, Collection<Long> ownerIds);
    Optional<InspectionImage> findByIdAndOwnerTypeAndOwnerId(Long id, ImageOwnerType type, Long ownerId);
    long countByOwnerTypeAndOwnerId(ImageOwnerType type, Long ownerId);
}
