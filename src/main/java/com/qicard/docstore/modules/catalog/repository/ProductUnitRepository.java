package com.qicard.docstore.modules.catalog.repository;

import com.qicard.docstore.modules.catalog.entity.ProductUnit;
import com.qicard.docstore.modules.catalog.enums.UnitType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductUnitRepository extends JpaRepository<ProductUnit, UUID> {

    List<ProductUnit> findAllByProductId(UUID productId);

    Optional<ProductUnit> findByIdAndProductId(UUID unitId, UUID productId);

    // SKU must be globally unique — checked before save
    boolean existsBySku(String sku);
    boolean existsBySkuAndIdNot(String sku, UUID unitId);

    Optional<ProductUnit> findByProductIdAndUnitType(UUID productId, UnitType unitType);

    // Override default methods
    @Override
    Optional<ProductUnit> findById(UUID id);

    @Override
    List<ProductUnit> findAll();

    // Lazy versions when you don't need the status
    @Query("SELECT pu FROM ProductUnit pu WHERE pu.product.id = :productId")
    List<ProductUnit> findAllByProductIdLazy(UUID productId);

    @Query("SELECT pu FROM ProductUnit pu WHERE pu.id = :id")
    Optional<ProductUnit> findByIdLazy(UUID id);
}