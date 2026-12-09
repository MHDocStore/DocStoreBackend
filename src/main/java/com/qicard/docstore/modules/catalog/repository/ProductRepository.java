package com.qicard.docstore.modules.catalog.repository;

import com.qicard.docstore.modules.catalog.entity.Product;
import com.qicard.docstore.modules.catalog.enums.ProductStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID> {

    // Merchant sees only their own products
    Page<Product> findAllByMerchantId(UUID merchantId, Pageable pageable);

    // Admin / support filtered view
    @Query("""
    SELECT p FROM Product p
    WHERE (:merchantId IS NULL OR p.merchant.id = :merchantId)
      AND (:category IS NULL OR p.category = :category)
      AND (
          :status IS NULL
          OR (:status = com.qicard.docstore.modules.catalog.enums.ProductStatus.DELETED AND p.deletedAt IS NOT NULL)
          OR (:status != com.qicard.docstore.modules.catalog.enums.ProductStatus.DELETED AND p.status = :status AND p.deletedAt IS NULL)
      )
    ORDER BY
      CASE
          WHEN p.deletedAt IS NOT NULL THEN 4
          WHEN p.status = com.qicard.docstore.modules.catalog.enums.ProductStatus.PENDING_REVIEW THEN 0
          WHEN p.status = com.qicard.docstore.modules.catalog.enums.ProductStatus.ACTIVE THEN 1
          WHEN p.status = com.qicard.docstore.modules.catalog.enums.ProductStatus.INACTIVE THEN 2
          ELSE 3
      END
    """)
    Page<Product> findAllFiltered(
            @Param("merchantId") UUID          merchantId,
            @Param("status")     ProductStatus status,
            @Param("category")   String        category,
            Pageable             pageable
    );

    //for doctor
    Page<Product> findAll(Pageable pageable);

    // Ownership check — used in //@PreAuthorize
    boolean existsByIdAndMerchantId(UUID productId, UUID merchantId);
}