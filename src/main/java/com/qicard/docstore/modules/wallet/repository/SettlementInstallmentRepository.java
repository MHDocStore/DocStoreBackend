package com.qicard.docstore.modules.wallet.repository;

import com.qicard.docstore.modules.wallet.dto.SettlementInstallmentWorklistResponse;
import com.qicard.docstore.modules.wallet.entity.SettlementInstallment;
import com.qicard.docstore.modules.wallet.enums.InstallmentRowStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SettlementInstallmentRepository extends JpaRepository<SettlementInstallment, UUID> {

    List<SettlementInstallment> findByOrderItemIdOrderBySeqAsc(UUID orderItemId);

    boolean existsByOrderItemId(UUID orderItemId);

    Optional<SettlementInstallment> findFirstByOrderItemIdOrderBySeqAsc(UUID orderItemId);

    /** The lowest-seq row that is still PENDING for this item — the only row settleable next. */
    Optional<SettlementInstallment> findFirstByOrderItemIdAndStatusOrderBySeqAsc(
            UUID orderItemId, InstallmentRowStatus status);

    /** The highest-seq row that is SETTLED for this item — the only row reversible. */
    Optional<SettlementInstallment> findFirstByOrderItemIdAndStatusOrderBySeqDesc(
            UUID orderItemId, InstallmentRowStatus status);

    long countByOrderItemIdAndStatus(UUID orderItemId, InstallmentRowStatus status);

    long countByOrderItemId(UUID orderItemId);

    Page<SettlementInstallment> findByMerchantIdAndStatus(
            UUID merchantId, InstallmentRowStatus status, Pageable pageable);

    Page<SettlementInstallment> findByMerchantIdAndStatusAndDueDateLessThanEqual(
            UUID merchantId, InstallmentRowStatus status, LocalDate dueDate, Pageable pageable);

    Page<SettlementInstallment> findByStatusAndDueDateLessThanEqual(
            InstallmentRowStatus status, LocalDate dueDate, Pageable pageable);

    @Query("""
        SELECT COALESCE(SUM(s.amount), 0) FROM SettlementInstallment s
        WHERE s.status = com.qicard.docstore.modules.wallet.enums.InstallmentRowStatus.SETTLED
          AND (:merchantId IS NULL OR s.merchant.id = :merchantId)
        """)
    BigDecimal sumSettledMerchantAmount(@Param("merchantId") UUID merchantId);

    @Query("""
        SELECT COALESCE(SUM(s.commissionShare), 0) FROM SettlementInstallment s
        WHERE s.status = com.qicard.docstore.modules.wallet.enums.InstallmentRowStatus.SETTLED
          AND (:merchantId IS NULL OR s.merchant.id = :merchantId)
        """)
    BigDecimal sumSettledCommission(@Param("merchantId") UUID merchantId);

    /**
     * Merchant share still owed — the PENDING counterpart of
     * {@link #sumSettledMerchantAmount}. Summed over the same population
     * (schedule rows) so that settled + unsettled is always exact.
     */
    @Query("""
        SELECT COALESCE(SUM(s.amount), 0) FROM SettlementInstallment s
        WHERE s.status = com.qicard.docstore.modules.wallet.enums.InstallmentRowStatus.PENDING
          AND (:merchantId IS NULL OR s.merchant.id = :merchantId)
        """)
    BigDecimal sumPendingMerchantAmount(@Param("merchantId") UUID merchantId);

    /** Company commission still owed — PENDING counterpart of {@link #sumSettledCommission}. */
    @Query("""
        SELECT COALESCE(SUM(s.commissionShare), 0) FROM SettlementInstallment s
        WHERE s.status = com.qicard.docstore.modules.wallet.enums.InstallmentRowStatus.PENDING
          AND (:merchantId IS NULL OR s.merchant.id = :merchantId)
        """)
    BigDecimal sumPendingCommission(@Param("merchantId") UUID merchantId);

    /**
     * Flat cross-merchant "installments due in a date range" worklist, with merchant/order/
     * product context projected directly (same avoid-N+1 rationale as
     * OrderItemRepository.searchSettlementItems — see its javadoc). {@code earlierUnsettled} is
     * NOT populated here (a constructor-expression can't project a correlated subquery list) —
     * SettlementService.searchDueInstallments fills it in per row after this query returns.
     */
    @Query("""
        SELECT new com.qicard.docstore.modules.wallet.dto.SettlementInstallmentWorklistResponse(
            s.id, s.orderItem.id, ord.idempotencyKey, m.id, m.storeName, p.nameAr, p.nameEn,
            s.seq, s.dueDate, s.dateProvisional, s.amount, s.commissionShare, s.status, s.settledAt
        )
        FROM SettlementInstallment s
            JOIN s.orderItem i
            JOIN i.order ord
            JOIN s.merchant m
            JOIN i.product p
        WHERE (:merchantId IS NULL OR m.id = :merchantId)
          AND (:status IS NULL OR s.status = :status)
          AND (CAST(:dueAfter AS java.time.LocalDate) IS NULL OR s.dueDate >= :dueAfter)
          AND (CAST(:dueBefore AS java.time.LocalDate) IS NULL OR s.dueDate <= :dueBefore)
        ORDER BY s.dueDate ASC, m.storeName ASC, s.seq ASC
        """)
    Page<SettlementInstallmentWorklistResponse> searchDueInstallments(
            @Param("merchantId") UUID merchantId,
            @Param("status") InstallmentRowStatus status,
            @Param("dueAfter") LocalDate dueAfter,
            @Param("dueBefore") LocalDate dueBefore,
            Pageable pageable
    );
}
