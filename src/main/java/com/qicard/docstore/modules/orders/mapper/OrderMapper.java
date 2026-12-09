package com.qicard.docstore.modules.orders.mapper;

import com.qicard.docstore.modules.orders.dto.response.OrderResponse;
import com.qicard.docstore.modules.orders.dto.response.OrderResponse.*;
import com.qicard.docstore.modules.orders.entity.Order;
import com.qicard.docstore.modules.orders.entity.OrderItem;
import com.qicard.docstore.modules.orders.entity.OrderTimeline;
import com.qicard.docstore.modules.orders.enums.OrderItemStatus;
import com.qicard.docstore.modules.orders.utils.QrPayloadCodec;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import com.qicard.docstore.modules.users.entity.Address;
import com.qicard.docstore.modules.users.entity.User;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Maps {@link Order} entities to {@link OrderResponse} DTOs.
 *
 * <p>Two public entry-points:
 * <ul>
 *   <li>{@link #toOrderResponse(Order)} – doctor / admin view: all merchant groups with all items.</li>
 *   <li>{@link #toMerchantOrderResponse(Order, UUID)} – merchant view: same envelope, but only the
 *       items belonging to the given merchant, and the subtotal reflects those items only.
 *       The fields {@code items} and {@code merchantSubtotal} on the root DTO are populated;
 *       {@code merchantGroups} is set to a single-element list containing the same data so the
 *       frontend receives a consistent shape regardless of caller role.</li>
 * </ul>
 */
@Component
public class OrderMapper {

    // ──────────────────────────────────────────────────────────────────────────
    //  Doctor / admin view — all merchants, all items
    // ──────────────────────────────────────────────────────────────────────────

    /**
     * Full order view used by the doctor app and admin dashboards.
     * All merchant groups and all items are included.
     */
    public OrderResponse toOrderResponse(Order order) {
        if (order == null) return null;

        // Group items by merchant
        Map<UUID, List<OrderItem>> byMerchant = groupItemsByMerchant(order.getItems());

        List<MerchantOrderGroup> groups = byMerchant.entrySet().stream()
                .map(e -> buildMerchantGroup(e.getKey(), e.getValue(), order))
                .collect(Collectors.toList());

        List<OrderItemInfo> itemInfos = order.getItems().stream()
                .map(this::mapOrderItem)
                .collect(Collectors.toList());

        return OrderResponse.builder()
                .id(order.getId())
                .idempotencyKey(order.getIdempotencyKey())
                .status(order.getStatus())
                .paymentType(order.getPaymentType())
                .totalAmount(order.getTotalAmount())
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .address(mapAddress(order.getAddress()))
                .merchantGroups(groups)
                .timeline(mapTimeline(order.getTimeline()))
                .customer(mapCustomer(order.getUser()))
                .merchantSubtotal(null)
                .items(itemInfos)
                .build();
    }

    // ──────────────────────────────────────────────────────────────────────────
    //  Merchant view — only this merchant's items + their subtotal
    // ──────────────────────────────────────────────────────────────────────────

    /**
     * Merchant-scoped view of an order.
     *
     * <p>The returned {@link OrderResponse} contains:
     * <ul>
     *   <li>{@code items} – only the {@link OrderItem}s belonging to {@code merchantId}.</li>
     *   <li>{@code merchantSubtotal} – sum of (unitPrice × qty − discountApplied) for those items.</li>
     *   <li>{@code merchantGroups} – single-element list mirroring the above (keeps the frontend
     *       shape consistent so it can iterate merchantGroups as usual).</li>
     *   <li>{@code customer} – buyer info so the merchant knows who placed the order.</li>
     *   <li>{@code totalAmount} – still the full order total (useful for context), NOT the
     *       merchant sub-total. The merchant sub-total is in {@code merchantSubtotal}.</li>
     * </ul>
     *
     * @param order      the full order entity (may contain items from multiple merchants)
     * @param merchantId the merchant whose items should be surfaced
     */
    public OrderResponse toMerchantOrderResponse(Order order, UUID merchantId) {
        if (order == null) return null;

        // Filter to only this merchant's items
        List<OrderItem> merchantItems = order.getItems() == null
                ? Collections.emptyList()
                : order.getItems().stream()
                .filter(item -> item.getMerchant() != null
                        && merchantId.equals(item.getMerchant().getId()))
                .collect(Collectors.toList());

        // Compute merchant-specific subtotal
        BigDecimal merchantSubtotal = order.getItems().stream()
                .filter(item -> item.getMerchant().getId().equals(merchantId))
                .filter(item -> item.getStatus() != OrderItemStatus.CANCELLED
//                        && item.getStatus() != OrderItemStatus.REFUNDED
                )
                .map(item -> item.getUnitPrice()
                        .multiply(BigDecimal.valueOf(item.getQty()))
                        .subtract(item.getDiscountPrice()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Map items to DTOs
        List<OrderItemInfo> itemInfos = merchantItems.stream()
                .map(this::mapOrderItem)
                .collect(Collectors.toList());

        // Build the single merchantGroup for this merchant
        String merchantName = merchantItems.isEmpty() ? null
                : merchantItems.get(0).getMerchant().getStoreName();

        MerchantOrderGroup group = MerchantOrderGroup.builder()
                .merchantId(merchantId)
                .merchantName(merchantName)
                .items(itemInfos)
                .subtotal(merchantSubtotal)
                .build();

        return OrderResponse.builder()
                .id(order.getId())
                .idempotencyKey(order.getIdempotencyKey())
                .status(order.getStatus())
                .paymentType(order.getPaymentType())
                .totalAmount(order.getTotalAmount())          // full order total for context
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .address(mapAddress(order.getAddress()))
                .timeline(mapTimeline(order.getTimeline()))
                // Merchant-specific fields
                .customer(mapCustomer(order.getUser()))
                .merchantSubtotal(merchantSubtotal)
                .items(itemInfos)
                // merchantGroups: single entry — keeps frontend shape consistent
                .merchantGroups(Collections.singletonList(group))
                .build();
    }

    // ──────────────────────────────────────────────────────────────────────────
    //  Private helpers
    // ──────────────────────────────────────────────────────────────────────────

    /**
     * Groups order items by their owning merchant's ID.
     */
    private Map<UUID, List<OrderItem>> groupItemsByMerchant(List<OrderItem> items) {
        if (items == null) return Collections.emptyMap();
        return items.stream()
                .filter(item -> item.getMerchant() != null)
                .collect(Collectors.groupingBy(item -> item.getMerchant().getId()));
    }

    /**
     * Builds a {@link MerchantOrderGroup} for the doctor/admin view.
     */
    private MerchantOrderGroup buildMerchantGroup(UUID merchantId,
                                                  List<OrderItem> items,
                                                  Order order) {
        BigDecimal subtotal = items.stream()
                .map(item -> item.getUnitPrice()
                        .multiply(BigDecimal.valueOf(item.getQty()))
                        .subtract(item.getDiscountPrice() != null
                                ? item.getDiscountPrice()
                                : BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String merchantName = items.get(0).getMerchant().getStoreName();

        List<OrderItemInfo> itemInfos = items.stream()
                .map(this::mapOrderItem)
                .collect(Collectors.toList());

        return MerchantOrderGroup.builder()
                .merchantId(merchantId)
                .merchantName(merchantName)
                .items(itemInfos)
                .subtotal(subtotal)
                .build();
    }

    private OrderItemInfo mapOrderItem(OrderItem item) {
        BigDecimal totalPrice = item.getUnitPrice()
                .multiply(BigDecimal.valueOf(item.getQty()))
                .subtract(item.getDiscountPrice() != null
                        ? item.getDiscountPrice()
                        : BigDecimal.ZERO);

        // Build the encoded payload to hand back to the client for QR rendering
        String qrPayload = item.getQrToken()!=null?
                QrPayloadCodec.encode(item.getOrder().getId(), item.getMerchant().getId(), item.getQrToken())
                :null;

        return OrderItemInfo.builder()
                .id(item.getId())
                .productId(item.getProduct() != null ? item.getProduct().getId() : null)
                .productName(item.getProduct() != null ? item.getProduct().getNameAr() : null)
                .itemProductStatus(item.getProduct().getStatus())
                .productUnitId(item.getProductUnit() != null ? item.getProductUnit().getId() : null)
                .unitName(item.getProductUnit() != null
                        ? item.getProductUnit().getUnitType().name()
                        : null)
                .qty(item.getQty())
                .unitPrice(item.getUnitPrice())
                .discountApplied(item.getDiscountPrice())
                .totalPrice(totalPrice)
                .paymentType(item.getPaymentType() != null? item.getPaymentType(): PaymentType.CARD)
                .installmentType(item.getInstallmentType())
                .installmentPrice(item.getInstallmentPrice())
                .installmentMonths(item.getInstallmentMonths())
                .status(item.getStatus())
                .cancelReason(item.getCancelReason())
                .captainName(item.getCaptain() != null? item.getCaptain().getName():null)
                .captainPhone(item.getCaptain() != null? item.getCaptain().getPhone():null)
                .qrPayload(qrPayload)
                .build();
    }

    private AddressInfo mapAddress(Address address) {
        if (address == null) return null;
        return AddressInfo.builder()
                .id(address.getId())
                .label(address.getLabel())
                .fullAddress(address.getFullAddress())
                .governorate(address.getGovernorate())
                .lat(address.getLat())
                .lng(address.getLng())
                .build();
    }

    private CustomerInfo mapCustomer(User user) {
        if (user == null) return null;
        return CustomerInfo.builder()
                .id(user.getId())
                .fullName(user.getProfile() != null ? user.getProfile().getFullName() : null)
                .email(user.getEmail())
                .phone(user.getPhone())
                .build();
    }

    private List<TimelineEntry> mapTimeline(List<OrderTimeline> timeline) {
        if (timeline == null) return Collections.emptyList();
        return timeline.stream()
                .map(this::toTimelineEntry)
                .collect(Collectors.toList());
    }

    /**
     * Maps a single {@link OrderTimeline} row to a {@link TimelineEntry} DTO. Shared by the full
     * order view, the dedicated timeline endpoint, and the live SSE stream so the shape stays
     * identical across all three.
     */
    public TimelineEntry toTimelineEntry(OrderTimeline t) {
        if (t == null) return null;
        return TimelineEntry.builder()
                .id(t.getId())
                .orderId(t.getOrder() != null ? t.getOrder().getId() : null)
                .orderKey(t.getOrder() != null ? t.getOrder().getIdempotencyKey() : null)
                .eventType(t.getEventType())
                .status(t.getStatus())
                .actorRole(t.getActorRole())
                .actorLabel(t.getActorLabel())
                .note(t.getNote())
                .actorName(t.getActor() != null && t.getActor().getProfile() != null
                        ? t.getActor().getProfile().getFullName()
                        : null)
                .occurredAt(t.getOccurredAt())
                .build();
    }
}