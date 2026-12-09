package com.qicard.docstore.modules.users.repository;

import com.qicard.docstore.modules.users.entity.MerchantDocument;
import com.qicard.docstore.modules.users.enums.MerchantDocumentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MerchantDocumentRepository extends JpaRepository<MerchantDocument, UUID> {

    List<MerchantDocument> findByMerchantIdAndDeletedAtIsNull(UUID merchantId);

    List<MerchantDocument> findByMerchantIdAndStatusAndDeletedAtIsNull(UUID merchantId, MerchantDocumentStatus status);

    Optional<MerchantDocument> findByIdAndMerchantIdAndDeletedAtIsNull(UUID id, UUID merchantId);

    // Cross-merchant admin KYC review queue — PENDING documents bubble to the top.
    @Query("""
        SELECT d FROM MerchantDocument d
        WHERE d.deletedAt IS NULL
          AND (:merchantId IS NULL OR d.merchantId = :merchantId)
          AND (:status IS NULL OR d.status = :status)
        ORDER BY CASE WHEN d.status = com.qicard.docstore.modules.users.enums.MerchantDocumentStatus.PENDING THEN 0 ELSE 1 END,
                 d.createdAt DESC
        """)
    Page<MerchantDocument> findAllFiltered(
            @Param("merchantId") UUID merchantId,
            @Param("status") MerchantDocumentStatus status,
            Pageable pageable);
}
