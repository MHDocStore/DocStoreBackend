package com.qicard.docstore.modules.catalog.repository;

import com.qicard.docstore.modules.catalog.entity.DiscountTier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DiscountTierRepository extends JpaRepository<DiscountTier, UUID> {

    List<DiscountTier> findAllByProductUnitId(UUID productUnitId);

    Optional<DiscountTier> findByIdAndProductUnitId(UUID tierId, UUID productUnitId);
}