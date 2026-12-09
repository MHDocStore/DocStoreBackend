package com.qicard.docstore.modules.advertising.repository;

import com.qicard.docstore.modules.advertising.entity.Advertisement;
import com.qicard.docstore.modules.advertising.enums.AdvertisementStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AdvertisementRepository extends JpaRepository<Advertisement, UUID> {

    /**
     * Returns all active, non-deleted ads ordered by {@code displayOrder} ascending.
     * Used by the doctor-facing feed endpoint.
     */
    List<Advertisement> findByStatusAndDeletedAtIsNullOrderByDisplayOrderAsc(
        AdvertisementStatus status
    );

    /**
     * Returns all non-deleted ads regardless of status (Admin management view),
     * ordered by {@code displayOrder} then creation time.
     */
    List<Advertisement> findByDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc();

    /**
     * Finds a single non-deleted ad by ID.
     * Used to verify existence before update / soft-delete.
     */
    Optional<Advertisement> findByIdAndDeletedAtIsNull(UUID id);
}
