package com.qicard.docstore.modules.orders.enums;

/**
 * Machine-readable semantic type of an {@link com.qicard.docstore.modules.orders.entity.OrderTimeline}
 * entry. Kept separate from the human {@code note} so the frontend can render a localized sentence
 * (e.g. "الطبيب أنشأ الطلب" / "merchant store Y moved order to shipped") from
 * {@code eventType + actorRole + actorLabel + occurredAt} instead of relying on an English note baked
 * in at write time.
 */
public enum TimelineEventType {
    /** Doctor created the order from the cart. */
    ORDER_CREATED,
    /** Order-level status changed (manual or auto-promoted). */
    ORDER_STATUS_CHANGED,
    /** Order was cancelled (by the doctor, or because every item ended up cancelled). */
    ORDER_CANCELLED,
    /** One or more items changed status (shipped, delivered, ...). */
    ITEM_STATUS_CHANGED,
    /** A single item was cancelled. */
    ITEM_CANCELLED,
    /** A captain was assigned to the merchant's items. */
    CAPTAIN_ASSIGNED,
    /** A captain was removed from the merchant's items. */
    CAPTAIN_REMOVED,
    /** Doctor confirmed delivery (QR scan) of a merchant's items. */
    DELIVERY_CONFIRMED
}
