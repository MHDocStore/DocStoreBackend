package com.qicard.docstore.modules.orders.repository;

import com.qicard.docstore.modules.orders.entity.Order;
import com.qicard.docstore.modules.orders.enums.OrderStatus;
import com.qicard.docstore.modules.users.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrderRepository extends JpaRepository<Order, UUID> {

    // ==================== USER QUERIES ====================

    Optional<Order> findByIdAndUserId(UUID orderId, UUID userId);

    boolean existsByIdAndUserId(UUID orderId, UUID userId);

    Page<Order> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Page<Order> findByUserId(UUID userId, Pageable pageable);

    List<Order> findByUserIdAndStatus(UUID userId, OrderStatus status);

    Optional<Order> findByIdempotencyKey(String idempotencyKey);

    /**
     * Idempotency lookup, scoped to the doctor who is retrying.
     *
     * <p>Keys are client-generated and only unique per device, so a global lookup could
     * hand doctor A the order doctor B created a moment earlier under the same key.
     * Retry protection only ever needs to match the caller's own orders.
     */
    Optional<Order> findByIdempotencyKeyAndUserId(String idempotencyKey, UUID userId);

    @Query("SELECT o FROM Order o WHERE o.user = :user AND o.status = :status")
    List<Order> findByUserAndStatus(@Param("user") User user, @Param("status") OrderStatus status);

    @Query("SELECT o FROM Order o WHERE o.user.id = :userId AND o.status IN :statuses")
    List<Order> findByUserIdAndStatusIn(@Param("userId") UUID userId, @Param("statuses") List<OrderStatus> statuses);

    long countByUserIdAndStatus(UUID userId, OrderStatus status);

    // ==================== USER QUERIES — OPTIMIZED (avoids N+1) ====================

    /**
     * Step 1: cheap query — IDs only, for a doctor's own order list, paginated.
     */
    @Query("""
        SELECT DISTINCT o.id, o.createdAt FROM Order o
        WHERE o.user.id = :userId
          AND (:statuses  IS NULL OR o.status IN :statuses)
          AND (CAST(:startDate AS java.time.OffsetDateTime) IS NULL OR o.createdAt >= :startDate)
          AND (CAST(:endDate   AS java.time.OffsetDateTime) IS NULL OR o.createdAt <= :endDate)
        """)
    Page<Object[]> findUserOrderIdsWithFilters(@Param("userId") UUID userId,
                                               @Param("statuses") List<OrderStatus> statuses,
                                               @Param("startDate") OffsetDateTime startDate,
                                               @Param("endDate") OffsetDateTime endDate,
                                               Pageable pageable);

    // ==================== MERCHANT QUERIES — OPTIMIZED (avoids N+1) ====================

    /**
     * Step 1: cheap query — IDs only, with all filters applied, correctly paginated.
     * Replaces findByMerchantId / findByMerchantIdAndStatuses / findByMerchantIdAndCustomerId /
     * findByMerchantIdAndDateRange / findMerchantOrdersWithFilters for the orders-list use case.
     */
    @Query("""
        SELECT DISTINCT o.id, o.createdAt FROM Order o
        JOIN o.items i
        WHERE i.merchant.id = :merchantId
          AND (:orderId    IS NULL OR o.id = :orderId)
          AND (:customerId IS NULL OR o.user.id = :customerId)
          AND (:statuses   IS NULL OR o.status IN :statuses)
          AND (CAST(:startDate AS java.time.OffsetDateTime) IS NULL OR o.createdAt >= :startDate)
          AND (CAST(:endDate   AS java.time.OffsetDateTime) IS NULL OR o.createdAt <= :endDate)
        """)
    Page<Object[]> findMerchantOrderIdsWithFilters(@Param("merchantId") UUID merchantId,
                                                   @Param("orderId") UUID orderId,
                                                   @Param("customerId") UUID customerId,
                                                   @Param("statuses") List<OrderStatus> statuses,
                                                   @Param("startDate") OffsetDateTime startDate,
                                                   @Param("endDate") OffsetDateTime endDate,
                                                   Pageable pageable);

    // ==================== ADMIN QUERIES — OPTIMIZED (avoids N+1) ====================

    /**
     * Step 1: cheap query — IDs only, for the admin/support global order list, paginated.
     * merchantId matches orders that include at least one item from that merchant (same join
     * pattern as findMerchantOrderIdsWithFilters).
     *
     * <p>{@code searchTerm} is one case-insensitive substring match across the order code, the
     * idempotency key and the customer name; pass null to skip it. It used to be two mutually
     * exclusive parameters, with the service guessing which one the admin meant by looking for a
     * digit in the term — a guess that stopped working once order numbers became short codes that
     * are often all letters ("KMFQZ" would have been searched as a customer name). Matching all
     * three columns needs no guess. Never matches the UUID primary key.
     */
    @Query("""
        SELECT DISTINCT o.id, o.createdAt FROM Order o
        JOIN o.items i
        JOIN o.user u
        LEFT JOIN u.profile p
        WHERE (:orderId    IS NULL OR o.id = :orderId)
          AND (:userId     IS NULL OR o.user.id = :userId)
          AND (:merchantId IS NULL OR i.merchant.id = :merchantId)
          AND (:statuses   IS NULL OR o.status IN :statuses)
          AND (CAST(:startDate AS java.time.OffsetDateTime) IS NULL OR o.createdAt >= :startDate)
          AND (CAST(:endDate   AS java.time.OffsetDateTime) IS NULL OR o.createdAt <= :endDate)
          AND (:searchTerm IS NULL
               OR LOWER(o.idempotencyKey) LIKE LOWER(CONCAT('%', CAST(:searchTerm AS string), '%'))
               OR LOWER(p.fullName)       LIKE LOWER(CONCAT('%', CAST(:searchTerm AS string), '%')))
        """)
    Page<Object[]> findAdminOrderIdsWithFilters(@Param("orderId") UUID orderId,
                                                @Param("userId") UUID userId,
                                                @Param("merchantId") UUID merchantId,
                                                @Param("statuses") List<OrderStatus> statuses,
                                                @Param("startDate") OffsetDateTime startDate,
                                                @Param("endDate") OffsetDateTime endDate,
                                                @Param("searchTerm") String searchTerm,
                                                Pageable pageable);

    // ==================== SHARED STEP 2 — fetch full graph by IDs (any caller) ====================

    /**
     * Step 2: fetch full graph for exactly those IDs — one round-trip per association,
     * batched via IN clause instead of N+1. Used by user/merchant/admin order list flows.
     * NOTE: only ONE @OneToMany collection (items) is fetch-joined here — Hibernate cannot
     * fetch-join two bags (items + timeline) in a single query (MultipleBagFetchException).
     * `timeline` is left lazy and is picked up via hibernate.default_batch_fetch_size
     * as a single batched IN query when the mapper accesses it.
     */
    @Query("""
        SELECT DISTINCT o FROM Order o
        LEFT JOIN FETCH o.items i
        LEFT JOIN FETCH i.product
        LEFT JOIN FETCH i.productUnit
        LEFT JOIN FETCH i.merchant
        LEFT JOIN FETCH o.address
        LEFT JOIN FETCH o.user u
        LEFT JOIN FETCH u.profile
        WHERE o.id IN :orderIds
        """)
    List<Order> findAllWithDetailsByIds(@Param("orderIds") List<UUID> orderIds);

    // ==================== MERCHANT QUERIES (legacy — kept for other call sites) ====================

    @Query("SELECT o FROM Order o JOIN o.items i WHERE i.merchant.id = :merchantId")
    Page<Order> findByMerchantId(@Param("merchantId") UUID merchantId, Pageable pageable);

    @Query("SELECT o FROM Order o JOIN o.items i WHERE i.merchant.id = :merchantId AND o.status IN :statuses")
    Page<Order> findByMerchantIdAndStatuses(@Param("merchantId") UUID merchantId,
                                            @Param("statuses") List<OrderStatus> statuses,
                                            Pageable pageable);

    @Query("SELECT o FROM Order o JOIN o.items i WHERE i.merchant.id = :merchantId AND o.id = :orderId")
    Optional<Order> findByIdAndMerchantId(@Param("orderId") UUID orderId,
                                          @Param("merchantId") UUID merchantId);

    @Query("SELECT o FROM Order o JOIN o.items i WHERE i.merchant.id = :merchantId AND o.user.id = :customerId")
    Page<Order> findByMerchantIdAndCustomerId(@Param("merchantId") UUID merchantId,
                                              @Param("customerId") UUID customerId,
                                              Pageable pageable);

    @Query("SELECT o FROM Order o JOIN o.items i WHERE i.merchant.id = :merchantId " +
            "AND o.createdAt BETWEEN :startDate AND :endDate")
    Page<Order> findByMerchantIdAndDateRange(@Param("merchantId") UUID merchantId,
                                             @Param("startDate") OffsetDateTime startDate,
                                             @Param("endDate") OffsetDateTime endDate,
                                             Pageable pageable);

    @Query("SELECT COUNT(o) FROM Order o JOIN o.items i WHERE i.merchant.id = :merchantId")
    long countByMerchantId(@Param("merchantId") UUID merchantId);

    @Query("SELECT COUNT(o) FROM Order o JOIN o.items i WHERE i.merchant.id = :merchantId AND o.status = :status")
    long countByMerchantIdAndStatus(@Param("merchantId") UUID merchantId,
                                    @Param("status") OrderStatus status);

    @Query("SELECT o FROM Order o JOIN o.items i WHERE i.merchant.id = :merchantId " +
            "AND o.status = :status AND o.createdAt < :date")
    List<Order> findByMerchantIdAndStatusAndCreatedAtBefore(@Param("merchantId") UUID merchantId,
                                                            @Param("status") OrderStatus status,
                                                            @Param("date") OffsetDateTime date);

    // ==================== ADMIN QUERIES (legacy — kept for other call sites) ====================

    @Query("SELECT o FROM Order o WHERE o.status IN :statuses")
    List<Order> findByStatuses(@Param("statuses") List<OrderStatus> statuses);

    @Query("SELECT o FROM Order o WHERE o.status IN :statuses")
    Page<Order> findByStatuses(@Param("statuses") List<OrderStatus> statuses, Pageable pageable);

    @Query("SELECT o FROM Order o WHERE o.createdAt BETWEEN :startDate AND :endDate")
    Page<Order> findByCreatedAtBetween(@Param("startDate") OffsetDateTime startDate,
                                       @Param("endDate") OffsetDateTime endDate,
                                       Pageable pageable);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.status IN :statuses")
    long countByStatusIn(@Param("statuses") List<OrderStatus> statuses);

    long countByStatus(OrderStatus status);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.createdAt BETWEEN :startDate AND :endDate")
    long countByCreatedAtBetween(@Param("startDate") OffsetDateTime startDate,
                                 @Param("endDate") OffsetDateTime endDate);

    @Query("SELECT o FROM Order o WHERE o.status = :status AND o.createdAt < :date")
    List<Order> findByStatusAndCreatedAtBefore(@Param("status") OrderStatus status,
                                               @Param("date") OffsetDateTime date);

    @Query("SELECT o FROM Order o WHERE o.status = :status AND o.createdAt BETWEEN :startDate AND :endDate")
    List<Order> findByStatusAndCreatedAtBetween(@Param("status") OrderStatus status,
                                                @Param("startDate") OffsetDateTime startDate,
                                                @Param("endDate") OffsetDateTime endDate);

    // ==================== AGGREGATION QUERIES ====================

    @Query("SELECT o.status, COUNT(o) FROM Order o GROUP BY o.status")
    List<Object[]> countOrdersByStatus();

    /**
     * Order status breakdown per merchant — counts DISTINCT orders (not items) that include at
     * least one item from that merchant, grouped by the order's overall status. An order with
     * items from multiple merchants is counted once per merchant it touches. Row shape:
     * [merchantId (UUID), storeName (String), status (OrderStatus), count (Long)].
     * merchantIds/startDate/endDate are optional (pass null to skip).
     */
    @Query("""
        SELECT i.merchant.id, i.merchant.storeName, o.status, COUNT(DISTINCT o.id)
        FROM Order o
        JOIN o.items i
        WHERE (:merchantIds IS NULL OR i.merchant.id IN :merchantIds)
          AND (CAST(:startDate AS java.time.OffsetDateTime) IS NULL OR o.createdAt >= :startDate)
          AND (CAST(:endDate   AS java.time.OffsetDateTime) IS NULL OR o.createdAt <= :endDate)
        GROUP BY i.merchant.id, i.merchant.storeName, o.status
        """)
    List<Object[]> countOrdersByMerchantAndStatus(@Param("merchantIds") List<UUID> merchantIds,
                                                  @Param("startDate") OffsetDateTime startDate,
                                                  @Param("endDate") OffsetDateTime endDate);

    /**
     * Total order count per merchant (DISTINCT orders, excluding cancelled items — same
     * convention as the revenue ranking), highest first. Row shape: [merchantId (UUID), storeName
     * (String), orderCount (Long)]. Powers the "number of orders per merchant" ranking widget,
     * the count-based counterpart to OrderItemRepository.sumRevenueByMerchant. merchantIds/
     * startDate/endDate are optional (pass null to skip).
     */
    @Query("""
        SELECT i.merchant.id, i.merchant.storeName, COUNT(DISTINCT o.id)
        FROM Order o
        JOIN o.items i
        WHERE i.status <> com.qicard.docstore.modules.orders.enums.OrderItemStatus.CANCELLED
          AND (:merchantIds IS NULL OR i.merchant.id IN :merchantIds)
          AND (CAST(:startDate AS java.time.OffsetDateTime) IS NULL OR o.createdAt >= :startDate)
          AND (CAST(:endDate   AS java.time.OffsetDateTime) IS NULL OR o.createdAt <= :endDate)
        GROUP BY i.merchant.id, i.merchant.storeName
        ORDER BY COUNT(DISTINCT o.id) DESC
        """)
    List<Object[]> countOrdersByMerchantRanking(@Param("merchantIds") List<UUID> merchantIds,
                                                @Param("startDate") OffsetDateTime startDate,
                                                @Param("endDate") OffsetDateTime endDate);

    @Query("SELECT o.user.id, COUNT(o) FROM Order o GROUP BY o.user.id")
    List<Object[]> countOrdersByUser();

    @Query("SELECT i.merchant.id, COUNT(o) FROM Order o JOIN o.items i GROUP BY i.merchant.id")
    List<Object[]> countOrdersByMerchant();

    @Query("SELECT FUNCTION('DATE', o.createdAt), COUNT(o) FROM Order o " +
            "WHERE o.createdAt BETWEEN :startDate AND :endDate " +
            "GROUP BY FUNCTION('DATE', o.createdAt) " +
            "ORDER BY FUNCTION('DATE', o.createdAt) DESC")
    List<Object[]> countOrdersByDateRange(@Param("startDate") OffsetDateTime startDate,
                                          @Param("endDate") OffsetDateTime endDate);

    @Query("SELECT SUM(o.totalAmount) FROM Order o")
    BigDecimal sumTotalAmount();

    @Query("SELECT SUM(o.totalAmount) FROM Order o WHERE o.createdAt BETWEEN :startDate AND :endDate")
    BigDecimal sumTotalAmountByDateRange(@Param("startDate") OffsetDateTime startDate,
                                         @Param("endDate") OffsetDateTime endDate);

    @Query("SELECT SUM(o.totalAmount) FROM Order o JOIN o.items i WHERE i.merchant.id = :merchantId")
    BigDecimal sumTotalAmountByMerchantId(@Param("merchantId") UUID merchantId);

    @Query("SELECT SUM(o.totalAmount) FROM Order o JOIN o.items i " +
            "WHERE i.merchant.id = :merchantId AND o.createdAt BETWEEN :startDate AND :endDate")
    BigDecimal sumTotalAmountByMerchantIdAndDateRange(@Param("merchantId") UUID merchantId,
                                                      @Param("startDate") OffsetDateTime startDate,
                                                      @Param("endDate") OffsetDateTime endDate);

    // ==================== COMPLEX FILTER QUERIES (legacy — kept for other call sites) ====================

    @Query("SELECT o FROM Order o WHERE " +
            "(:orderId IS NULL OR o.id = :orderId) AND " +
            "(:userId IS NULL OR o.user.id = :userId) AND " +
            "(:statuses IS NULL OR o.status IN :statuses) AND " +
            "(:startDate IS NULL OR o.createdAt >= :startDate) AND " +
            "(:endDate IS NULL OR o.createdAt <= :endDate)")
    Page<Order> findOrdersWithFilters(@Param("orderId") UUID orderId,
                                      @Param("userId") UUID userId,
                                      @Param("statuses") List<OrderStatus> statuses,
                                      @Param("startDate") OffsetDateTime startDate,
                                      @Param("endDate") OffsetDateTime endDate,
                                      Pageable pageable);

    @Query("SELECT o FROM Order o JOIN o.items i WHERE " +
            "i.merchant.id = :merchantId AND " +
            "(:orderId IS NULL OR o.id = :orderId) AND " +
            "(:customerId IS NULL OR o.user.id = :customerId) AND " +
            "(:statuses IS NULL OR o.status IN :statuses) AND " +
            "(:startDate IS NULL OR o.createdAt >= :startDate) AND " +
            "(:endDate IS NULL OR o.createdAt <= :endDate)")
    Page<Order> findMerchantOrdersWithFilters(@Param("merchantId") UUID merchantId,
                                              @Param("orderId") UUID orderId,
                                              @Param("customerId") UUID customerId,
                                              @Param("statuses") List<OrderStatus> statuses,
                                              @Param("startDate") OffsetDateTime startDate,
                                              @Param("endDate") OffsetDateTime endDate,
                                              Pageable pageable);

    // ==================== DASHBOARD QUERIES ====================

    @Query("SELECT COUNT(o) FROM Order o WHERE o.status = :status AND o.createdAt >= :startDate")
    long countByStatusAndCreatedAtAfter(@Param("status") OrderStatus status,
                                        @Param("startDate") OffsetDateTime startDate);

    @Query("SELECT COUNT(o) FROM Order o WHERE o.createdAt >= :startDate")
    long countByCreatedAtAfter(@Param("startDate") OffsetDateTime startDate);

    @Query("SELECT o FROM Order o WHERE o.createdAt >= :startDate ORDER BY o.createdAt DESC")
    List<Order> findRecentOrders(@Param("startDate") OffsetDateTime startDate, Pageable pageable);

    @Query("SELECT o FROM Order o WHERE o.status = :status ORDER BY o.createdAt ASC")
    List<Order> findOldestOrdersByStatus(@Param("status") OrderStatus status, Pageable pageable);

    // ==================== MERCHANT DASHBOARD — SALES CHART / PAYMENT SPLIT ====================

    /**
     * Line-level rows (order createdAt, item unitPrice/qty/discountPrice) for a merchant's
     * non-cancelled items within a date range — used to bucket per-day/week/month sales totals.
     * Bucketing/summing happens in the service layer so daily/weekly/monthly grouping doesn't
     * need database-specific date functions.
     */
    @Query("""
        SELECT o.createdAt, i.unitPrice, i.qty, i.discountPrice FROM Order o
        JOIN o.items i
        WHERE i.merchant.id = :merchantId
          AND i.status <> com.qicard.docstore.modules.orders.enums.OrderItemStatus.CANCELLED
          AND o.createdAt BETWEEN :startDate AND :endDate
        """)
    List<Object[]> findMerchantSalesRowsByDateRange(@Param("merchantId") UUID merchantId,
                                                    @Param("startDate") OffsetDateTime startDate,
                                                    @Param("endDate") OffsetDateTime endDate);

    /**
     * Line-level rows (order paymentType, item unitPrice/qty/discountPrice) for a merchant's
     * non-cancelled items, all-time — used to compute the CARD vs INSTALLMENT revenue split.
     */
    @Query("""
        SELECT o.paymentType, i.unitPrice, i.qty, i.discountPrice FROM Order o
        JOIN o.items i
        WHERE i.merchant.id = :merchantId
          AND i.status <> com.qicard.docstore.modules.orders.enums.OrderItemStatus.CANCELLED
        """)
    List<Object[]> findMerchantPaymentSplitRows(@Param("merchantId") UUID merchantId);
}
