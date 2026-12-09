package com.qicard.docstore.modules.orders.repository;

import com.qicard.docstore.modules.orders.entity.OrderItem;
import com.qicard.docstore.modules.orders.enums.ItemSettlementStatus;
import com.qicard.docstore.modules.orders.enums.OrderItemStatus;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, UUID> {

    List<OrderItem> findByOrderId(UUID orderId);

    List<OrderItem> findByOrderIdAndMerchantId(UUID orderId, UUID merchantId);

    boolean existsByOrderIdAndMerchantId(UUID orderId, UUID merchantId);

    List<OrderItem> findByProductIdAndStatus(UUID productId, OrderItemStatus statuses);

    /**
     * Total revenue (unitPrice * qty - discountPrice) per merchant across every non-cancelled
     * order item in the system, highest revenue first. Row shape: [merchantId (UUID), storeName
     * (String), revenue (BigDecimal)]. Used for the admin/sales-manager merchant revenue ranking.
     * merchantIds/startDate/endDate are all optional (pass null to skip) — merchantIds narrows to
     * that set of merchants, startDate/endDate filter on the owning order's createdAt.
     */
    @Query("""
        SELECT i.merchant.id, i.merchant.storeName,
               SUM(i.unitPrice * i.qty - i.discountPrice)
        FROM OrderItem i
        WHERE i.status <> com.qicard.docstore.modules.orders.enums.OrderItemStatus.CANCELLED
          AND (:merchantIds IS NULL OR i.merchant.id IN :merchantIds)
          AND (CAST(:startDate AS java.time.OffsetDateTime) IS NULL OR i.order.createdAt >= :startDate)
          AND (CAST(:endDate   AS java.time.OffsetDateTime) IS NULL OR i.order.createdAt <= :endDate)
        GROUP BY i.merchant.id, i.merchant.storeName
        ORDER BY SUM(i.unitPrice * i.qty - i.discountPrice) DESC
        """)
    List<Object[]> sumRevenueByMerchant(@Param("merchantIds") List<UUID> merchantIds,
                                        @Param("startDate") OffsetDateTime startDate,
                                        @Param("endDate") OffsetDateTime endDate);

    /**
     * Same revenue calculation as {@link #sumRevenueByMerchant}, but split by the owning
     * order's paymentType per merchant — used to compute each merchant's CARD vs INSTALLMENT
     * revenue ratio. Row shape: [merchantId (UUID), storeName (String), paymentType (PaymentType),
     * revenue (BigDecimal)]. Same optional merchantIds/startDate/endDate filters.
     */
    @Query("""
        SELECT i.merchant.id, i.merchant.storeName, i.order.paymentType,
               SUM(i.unitPrice * i.qty - i.discountPrice)
        FROM OrderItem i
        WHERE i.status <> com.qicard.docstore.modules.orders.enums.OrderItemStatus.CANCELLED
          AND (:merchantIds IS NULL OR i.merchant.id IN :merchantIds)
          AND (CAST(:startDate AS java.time.OffsetDateTime) IS NULL OR i.order.createdAt >= :startDate)
          AND (CAST(:endDate   AS java.time.OffsetDateTime) IS NULL OR i.order.createdAt <= :endDate)
        GROUP BY i.merchant.id, i.merchant.storeName, i.order.paymentType
        """)
    List<Object[]> sumRevenueByMerchantAndPaymentType(@Param("merchantIds") List<UUID> merchantIds,
                                                       @Param("startDate") OffsetDateTime startDate,
                                                       @Param("endDate") OffsetDateTime endDate);

    // ==================== SETTLEMENT ====================

    /** Sum of merchant gross (pre-commission) amount, all merchants or one (merchantId nullable). */
    @Query("""
        SELECT COALESCE(SUM(i.merchantGrossAmount), 0) FROM OrderItem i
        WHERE i.status <> com.qicard.docstore.modules.orders.enums.OrderItemStatus.CANCELLED
          AND i.merchantGrossAmount IS NOT NULL
          AND (:merchantId IS NULL OR i.merchant.id = :merchantId)
        """)
    BigDecimal sumMerchantGrossAmount(@Param("merchantId") UUID merchantId);

    /** Sum of company commission amount, all merchants or one (merchantId nullable). */
    @Query("""
        SELECT COALESCE(SUM(i.commissionAmount), 0) FROM OrderItem i
        WHERE i.status <> com.qicard.docstore.modules.orders.enums.OrderItemStatus.CANCELLED
          AND i.commissionAmount IS NOT NULL
          AND (:merchantId IS NULL OR i.merchant.id = :merchantId)
        """)
    BigDecimal sumCommissionAmount(@Param("merchantId") UUID merchantId);

    /** Sum of merchant net (post-commission) amount, all merchants or one (merchantId nullable). */
    @Query("""
        SELECT COALESCE(SUM(i.merchantNetAmount), 0) FROM OrderItem i
        WHERE i.status <> com.qicard.docstore.modules.orders.enums.OrderItemStatus.CANCELLED
          AND i.merchantNetAmount IS NOT NULL
          AND (:merchantId IS NULL OR i.merchant.id = :merchantId)
        """)
    BigDecimal sumMerchantNetAmount(@Param("merchantId") UUID merchantId);

    /**
     * Filtered, paginated settlement item listing shared by the merchant and admin screens.
     * Every filter is optional (pass null to skip it). qLikePattern matches product name (AR/EN),
     * merchant store name, or buyer full name, case-insensitively.
     *
     * <p>from/to apply to deliveredAt when deliveryDateFilter is true, or to each item's
     * SettlementInstallment due dates (via EXISTS, to avoid row duplication) when false.
     *
     * <p>Items with settlementStatus NOT_ELIGIBLE or EXCLUDED are never shown — when
     * settlementStatus is left null (the "All" tab), only PENDING / PARTIALLY_SETTLED / SETTLED
     * items are returned; passing an explicit settlementStatus still narrows to exactly that one.
     *
     * <p>qLikePattern must be a pre-built "%needle%" pattern (already lower-cased) computed by the
     * caller — NOT the raw search term. See prior note on the JAVA_OBJECT/bytea CONCAT() bug.
     *
     * <p>Selects a {@code SettlementItemResponse} constructor expression directly instead of the
     * {@code OrderItem} entity to avoid N+1 lazy-loads on Order/Merchant/Product.
     */
    @Query("""
    SELECT new com.qicard.docstore.modules.wallet.dto.SettlementItemResponse(
        i.id, ord.idempotencyKey, m.id, m.storeName, m.idmsAccountRef, p.nameAr, p.nameEn, i.qty,
        i.merchantGrossAmount, i.commissionAmount, i.merchantNetAmount,
        i.paymentType, i.installmentType, i.installmentMonths, i.settlementStatus, i.deliveredAt
    )
    FROM OrderItem i
        JOIN i.order ord
        JOIN i.merchant m
        JOIN i.product p
        LEFT JOIN ord.user u
        LEFT JOIN u.profile prof
    WHERE i.status <> com.qicard.docstore.modules.orders.enums.OrderItemStatus.CANCELLED
      AND (:merchantId IS NULL OR m.id = :merchantId)
      AND (
          (:settlementStatus IS NULL AND i.settlementStatus IN (
              com.qicard.docstore.modules.orders.enums.ItemSettlementStatus.PENDING,
              com.qicard.docstore.modules.orders.enums.ItemSettlementStatus.PARTIALLY_SETTLED,
              com.qicard.docstore.modules.orders.enums.ItemSettlementStatus.SETTLED
          ))
          OR i.settlementStatus = :settlementStatus
      )
      AND (:paymentType IS NULL OR i.paymentType = :paymentType)
      AND (
          :financedType IS NULL
          OR (:financedType = 'FINANCED'
              AND i.paymentType = com.qicard.docstore.modules.payments.enums.PaymentType.INSTALLMENT
              AND i.installmentType = com.qicard.docstore.modules.installments.enums.InstallmentType.FINANCED)
          OR (:financedType = 'NOT_FINANCED'
              AND i.paymentType = com.qicard.docstore.modules.payments.enums.PaymentType.INSTALLMENT
              AND i.installmentType <> com.qicard.docstore.modules.installments.enums.InstallmentType.FINANCED)
      )
      AND (:orderId IS NULL OR ord.id = :orderId)
      AND (
          (:deliveryDateFilter = TRUE
              AND (CAST(:from AS java.time.OffsetDateTime) IS NULL OR i.deliveredAt >= :from)
              AND (CAST(:to AS java.time.OffsetDateTime) IS NULL OR i.deliveredAt <= :to)
          )
          OR
          (:deliveryDateFilter = FALSE
              AND (
                  (CAST(:from AS java.time.OffsetDateTime) IS NULL AND CAST(:to AS java.time.OffsetDateTime) IS NULL)
                  OR EXISTS (
                      SELECT 1
                      FROM SettlementInstallment si
                      WHERE si.orderItem = i
                        AND (CAST(:from AS java.time.OffsetDateTime) IS NULL OR si.dueDate >= CAST(:from AS date))
                        AND (CAST(:to AS java.time.OffsetDateTime) IS NULL OR si.dueDate <= CAST(:to AS date))
                  )
              )
          )
      )
      AND (:qLikePattern IS NULL
           OR LOWER(p.nameEn) LIKE :qLikePattern
           OR LOWER(p.nameAr) LIKE :qLikePattern
           OR LOWER(m.storeName) LIKE :qLikePattern
           OR LOWER(prof.fullName) LIKE :qLikePattern)
    ORDER BY i.createdAt DESC
    """)
    Page<com.qicard.docstore.modules.wallet.dto.SettlementItemResponse> searchSettlementItems(
            @Param("merchantId") UUID merchantId,
            @Param("settlementStatus") ItemSettlementStatus settlementStatus,
            @Param("paymentType") PaymentType paymentType,
            @Param("financedType") String financedType,
            @Param("orderId") UUID orderId,
            @Param("from") OffsetDateTime from,
            @Param("to") OffsetDateTime to,
            @Param("deliveryDateFilter") boolean deliveryDateFilter,
            @Param("qLikePattern") String qLikePattern,
            Pageable pageable
    );

}
