package com.qicard.docstore.modules.orders.enums;

/**
 * Settlement status of a single {@link com.qicard.docstore.modules.orders.entity.OrderItem} —
 * i.e. whether the company has paid the merchant's share of this item yet.
 *
 * <p>Independent from {@link OrderItemStatus} (which tracks fulfillment: shipped/delivered/...).
 * An item only starts its settlement lifecycle once it is DELIVERED.
 */
public enum ItemSettlementStatus {
    /** Not yet delivered — no settlement schedule exists. */
    NOT_ELIGIBLE,
    /** Delivered, schedule generated, nothing settled yet. */
    PENDING,
    /** Multi-month (36-months) item with some — but not all — months settled. */
    PARTIALLY_SETTLED,
    /** Every row in the settlement schedule has been settled. */
    SETTLED,
    /** Item cancelled/returned after delivery — excluded from settlement. Reserved for later. */
    EXCLUDED
}
