package com.qicard.docstore.modules.orders.dto.response;

import com.qicard.docstore.modules.catalog.enums.ProductStatus;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.orders.enums.OrderItemStatus;
import com.qicard.docstore.modules.orders.enums.OrderStatus;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Order response with details")
public class OrderResponse {

    @Schema(description = "Order unique identifier")
    private UUID id;

    @Schema(description = "Order number — short, unique, never reused; also the exactly-once key", example = "K3F9Q")
    private String idempotencyKey;

    @Schema(description = "Order status")
    private OrderStatus status;

    @Schema(description = "Payment method")
    private PaymentType paymentType;

    @Schema(description = "Total order amount")
    private BigDecimal totalAmount;

    @Schema(description = "Order creation timestamp")
    private OffsetDateTime createdAt;

    @Schema(description = "Order last update timestamp")
    private OffsetDateTime updatedAt;

    @Schema(description = "Delivery address")
    private AddressInfo address;

    @Schema(description = "Order items grouped by merchant")
    private List<MerchantOrderGroup> merchantGroups;

    @Schema(description = "Order timeline history")
    private List<TimelineEntry> timeline;

    // ===== ADD THESE FIELDS FOR MERCHANT VIEW =====

    @Schema(description = "Customer information (for merchant view)")
    private CustomerInfo customer;

    @Schema(description = "Merchant's subtotal (for merchant view)")
    private BigDecimal merchantSubtotal;

    @Schema(description = "Merchant's items in this order (for merchant view)")
    private List<OrderItemInfo> items;

    // ===== INNER CLASSES =====

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Address information")
    public static class AddressInfo {
        private UUID id;
        private String label;
        private String fullAddress;
        private String governorate;
        private BigDecimal lat;
        private BigDecimal lng;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Customer information")
    public static class CustomerInfo {
        private UUID id;
        private String fullName;
        private String email;
        private String phone;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Order items grouped by merchant")
    public static class MerchantOrderGroup {
        private UUID merchantId;
        private String merchantName;
        private List<OrderItemInfo> items;
        private BigDecimal subtotal;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Order item information")
    public static class OrderItemInfo {
        private UUID id;
        private UUID productId;
        private String productName;
        private UUID productUnitId;
        private String unitName;
        private int qty;
        private BigDecimal unitPrice;
        private BigDecimal discountApplied;
        private BigDecimal totalPrice;
        private OrderItemStatus status;
        private String captainName;
        private String captainPhone;
        private String qrPayload;
        private PaymentType paymentType = PaymentType.CARD;
        private InstallmentType installmentType;
        private BigDecimal installmentPrice;
        private Integer installmentMonths;
        private ProductStatus itemProductStatus;
        private String cancelReason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Timeline entry")
    public static class TimelineEntry {
        @Schema(description = "Timeline entry id — stable key for de-duplicating REST snapshot vs SSE stream")
        private UUID id;

        @Schema(description = "Owning order id. Populated on the merchant/global feed; may be null on a per-order embedded timeline.")
        private UUID orderId;

        @Schema(description = "Short human display id for the owning order (its order number) — e.g. \"order #K3F9Q\". Feed views only.")
        private String orderKey;

        @Schema(description = "Machine-readable event type — render a localized sentence from this")
        private com.qicard.docstore.modules.orders.enums.TimelineEventType eventType;

        @Schema(description = "Order status at the time of this entry")
        private OrderStatus status;

        @Schema(description = "Role the actor acted as (DOCTOR, MERCHANT, CAPTAIN, ADMIN, SYSTEM)")
        private com.qicard.docstore.modules.orders.enums.ActorRole actorRole;

        @Schema(description = "Display label for the actor: store name for merchants, full name otherwise")
        private String actorLabel;

        @Schema(description = "Optional free-text remark (e.g. cancellation reason)")
        private String note;

        @Schema(description = "Actor's user full name, when available")
        private String actorName;

        @Schema(description = "When this entry occurred")
        private OffsetDateTime occurredAt;
    }
}