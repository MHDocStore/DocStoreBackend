package com.qicard.docstore.modules.orders.repository;

import com.qicard.docstore.modules.orders.entity.OrderTimeline;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface OrderTimelineRepository extends JpaRepository<OrderTimeline, UUID> {

    /** Full history for one order, oldest → newest (initial snapshot for the order-detail page). */
    List<OrderTimeline> findByOrderIdOrderByOccurredAtAsc(UUID orderId);

    /**
     * Merchant feed: timeline entries across every order this merchant participates in (has at least
     * one item in), newest → oldest. {@code JOIN FETCH} the order so the mapper can read
     * {@code orderId}/{@code orderKey} without a lazy load. Cap the result via {@code Pageable}.
     */
    @Query("""
            SELECT t FROM OrderTimeline t
            JOIN FETCH t.order o
            WHERE o.id IN (SELECT i.order.id FROM OrderItem i WHERE i.merchant.id = :merchantId)
            ORDER BY t.occurredAt DESC
            """)
    List<OrderTimeline> findMerchantFeed(@Param("merchantId") UUID merchantId, Pageable pageable);

    /** Global/admin feed: timeline entries across all orders, newest → oldest. */
    @Query("""
            SELECT t FROM OrderTimeline t
            JOIN FETCH t.order o
            ORDER BY t.occurredAt DESC
            """)
    List<OrderTimeline> findGlobalFeed(Pageable pageable);
}