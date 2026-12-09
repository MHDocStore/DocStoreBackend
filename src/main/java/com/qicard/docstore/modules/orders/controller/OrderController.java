package com.qicard.docstore.modules.orders.controller;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.orders.dto.OrderStats;
import com.qicard.docstore.modules.orders.dto.SignOrderDeliveryDTO;
import com.qicard.docstore.modules.orders.dto.SystemOrderStats;
import com.qicard.docstore.modules.orders.dto.request.*;
import com.qicard.docstore.modules.orders.dto.response.MerchantOrderCountResponse;
import com.qicard.docstore.modules.orders.dto.response.MerchantPaymentSplitResponse;
import com.qicard.docstore.modules.orders.dto.response.MerchantRevenueResponse;
import com.qicard.docstore.modules.orders.dto.response.MerchantStatusBreakdownResponse;
import com.qicard.docstore.modules.orders.dto.response.OrderResponse;
import com.qicard.docstore.modules.orders.service.OrderService;
import com.qicard.docstore.modules.users.enums.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Order Management", description = "APIs for managing orders (User, Merchant, Admin)")
@SecurityRequirement(name = "Bearer Authentication")
public class OrderController {

    private final OrderService orderService;

    // ==================== USER ENDPOINTS ====================

    @PostMapping
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "Create order", description = "Create a new order from the user's cart")
    public ResponseEntity<OrderResponse> createOrder(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid @RequestBody CreateOrderRequest request) {
        log.info("Creating order for user: {}", principal.userId());
        OrderResponse response = orderService.createOrder(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/next-code")
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(
            summary = "Reserve an order number",
            description = "Returns the next order number (5 characters, e.g. \"K3F9Q\") — unique across "
                        + "the whole system and never reused. The app calls this once per checkout and "
                        + "sends the value back as CreateOrderRequest.idempotencyKey, including on every "
                        + "retry, so a request whose response was lost returns the order that already "
                        + "exists instead of placing a second one. Numbers that are never used are "
                        + "simply skipped."
    )
    public ResponseEntity<Map<String, String>> nextOrderCode() {
        return ResponseEntity.ok(Map.of("orderCode", orderService.nextOrderCode()));
    }

    @GetMapping("/{orderId}")
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "Get order by ID", description = "Get a specific order by ID for the authenticated user")
    public ResponseEntity<OrderResponse> getOrder(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID orderId) {
        log.info("Getting order: {} for user: {}", orderId, principal.userId());
        OrderResponse response = orderService.getOrder(principal.userId(), orderId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{orderId}/timeline")
    @PreAuthorize("hasAnyRole('DOCTOR', 'MERCHANT', 'ADMIN', 'SUPPORT')")
    @Operation(summary = "Get order timeline",
            description = "Full chronological history of an order (created, shipped, cancelled, ...). " +
                    "Load this once as the initial snapshot, then subscribe to " +
                    "GET /api/v1/stream/orders/{orderId}/timeline for live appends, de-duplicating by entry id.")
    public ResponseEntity<List<OrderResponse.TimelineEntry>> getOrderTimeline(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID orderId) {
        log.info("Getting timeline for order: {}", orderId);
        return ResponseEntity.ok(orderService.getOrderTimeline(orderId, principal));
    }

    @GetMapping("/timeline")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT', 'MERCHANT')")
    @Operation(summary = "Get timeline feed (merchant / global)",
            description = "Recent timeline entries, newest → oldest, for a dashboard. " +
                    "Merchants always see their own scope; ADMIN/SUPPORT may pass merchantId to scope to one " +
                    "merchant or omit it for the global feed across all merchants. size caps the most-recent " +
                    "entries (default 5). Load this as the initial snapshot, then receive live " +
                    "'order.timeline_appended' events on GET /api/v1/stream/dashboard (same merchantId scope), " +
                    "de-duplicating by entry id.")
    public ResponseEntity<List<OrderResponse.TimelineEntry>> getTimelineFeed(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(defaultValue = "5") int size) {
        UUID effectiveMerchantId = principal.role() == UserRole.MERCHANT
                ? principal.merchantId()
                : merchantId;
        log.info("Getting timeline feed for merchant: {}, size: {}", effectiveMerchantId, size);
        return ResponseEntity.ok(orderService.getTimelineFeed(effectiveMerchantId, size));
    }

    @GetMapping
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "Get user orders", description = "Get all orders for the authenticated user with pagination")
    public ResponseEntity<List<OrderResponse>> getUserOrders(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        log.info("Getting orders for user: {}, page: {}, size: {}", principal.userId(), page, size);
        List<OrderResponse> orders = orderService.getUserOrders(principal.userId(), page, size);
        return ResponseEntity.ok(orders);
    }

    @PutMapping("/{orderId}/cancel")
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "Cancel order", description = "Cancel a specific order (only if in DRAFT or CONFIRMED status)")
    public ResponseEntity<OrderResponse> cancelOrder(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID orderId,
            @RequestParam(required = false) String reason) {
        log.info("Cancelling order: {} for user: {}, reason: {}", orderId, principal.userId(), reason);
        OrderResponse response = orderService.cancelOrder(principal.userId(), orderId, reason);
        return ResponseEntity.ok(response);
    }

    // ==================== MERCHANT ENDPOINTS ====================

    @GetMapping("/merchant")
    @PreAuthorize("hasRole('MERCHANT')")
    @Operation(summary = "Get merchant orders",
            description = "Get orders for the authenticated merchant with filters")
    public ResponseEntity<Page<OrderResponse>> getMerchantOrders(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid OrderFilterRequest filter,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        log.info("Getting merchant orders for: {}, page: {}, size: {}", principal.merchantId(), page, size);
        Page<OrderResponse> orders = orderService.getMerchantOrders(
                principal.merchantId(), filter, page, size);
        return ResponseEntity.ok(orders);
    }

    @GetMapping("/merchant/stats")
    @PreAuthorize("hasRole('MERCHANT')")
    @Operation(summary = "Get merchant order statistics",
            description = "Get order statistics for the authenticated merchant")
    public ResponseEntity<OrderStats> getMerchantStats(
            @AuthenticationPrincipal DocStorePrincipal principal) {
        log.info("Getting merchant stats for: {}", principal.merchantId());
        OrderStats stats = orderService.getMerchantOrderStats(principal.merchantId());
        return ResponseEntity.ok(stats);
    }

    @GetMapping("/merchant/{orderId}")
    @PreAuthorize("hasRole('MERCHANT')")
    @Operation(summary = "Get merchant order details",
            description = "Get detailed information about a specific order for the merchant")
    public ResponseEntity<OrderResponse> getMerchantOrder(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID orderId) {
        log.info("Getting merchant order: {} for merchant: {}", orderId, principal.merchantId());
        // Use the same service method to get merchant-specific order details
        Page<OrderResponse> orders = orderService.getMerchantOrders(
                principal.merchantId(),
                OrderFilterRequest.builder().orderId(orderId).build(),
                0, 1);
        if (orders.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(orders.getContent().get(0));
    }

    @PutMapping("/merchant/{orderId}/status")
    @PreAuthorize("hasRole('MERCHANT')")
    @Operation(summary = "Update order status (Merchant)",
            description = "Update the status of a specific order as a merchant")
    public ResponseEntity<OrderResponse> updateOrderStatusByMerchant(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID orderId,
            @Valid @RequestBody OrderUpdateRequest request) {
        log.info("Merchant: {} updating order: {} status to: {}", principal.merchantId(), orderId, request.getStatus());
        OrderResponse updatedOrder = orderService.updateOrderStatus(
                orderId, principal.merchantId(), request, false);
        return ResponseEntity.ok(updatedOrder);
    }



    @PutMapping("/merchant/{orderId}/items/status")
    @Operation(
            summary = "Update merchant's items status",
            description = """
        Merchant updates the status of ALL his items in a specific order.

        Allowed transitions (OrderItemStatus):
          NEW → SHIPPED      : merchant prepared and handed items to admin courier
          SHIPPED → DELIVERED: items confirmed delivered to admin
          NEW/SHIPPED → CANCELLED

        Order.status is auto-promoted:
          Any merchant SHIPPED + Order was NEW   → Order becomes PROCESSING
          ALL merchants DELIVERED                → Order becomes DELIVERED
          ALL merchants CANCELLED                → Order becomes CANCELLED
        """
    )
    @PreAuthorize("hasRole('MERCHANT')")
    public ResponseEntity<OrderResponse> updateMerchantItemsStatus(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID orderId,
            @Valid @RequestBody MerchantItemStatusRequest request) {
        log.info("Merchant: {} updating items in order: {} to: {}",
                principal.merchantId(), orderId, request.getStatus());
        OrderResponse response = orderService.updateMerchantItemsStatus(
                orderId, principal.merchantId(), request);
        return ResponseEntity.ok(response);
    }


    @PutMapping("/merchant/{orderId}/items/{itemId}/cancel")
    @Operation(
            summary = "Cancel a single item (Merchant)",
            description = """
        Merchant cancels one specific item in an order.
        Only items in NEW or SHIPPED status can be cancelled.
        Stock is restored automatically.
        The main Order.status is NOT changed — admin handles partial order decisions.
        """
    )
    @PreAuthorize("hasRole('MERCHANT')")
    public ResponseEntity<OrderResponse> cancelMerchantItem(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID orderId,
            @PathVariable UUID itemId,
            @RequestParam(required = false) String reason) {
        log.info("Merchant: {} cancelling item: {} in order: {}", principal.merchantId(), itemId, orderId);
        OrderResponse response = orderService.cancelMerchantItem(
                orderId, principal.merchantId(), itemId, reason);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/merchant/{orderId}/cancel")
    @Operation(
            summary = "Cancel the whole order for this merchant (Merchant)",
            description = """
    Merchant cancels ALL of his items in the order with one call.
    A cancellation reason is mandatory (1–500 characters) and is stored on every cancelled item
    and written to the order timeline.
    Items in NEW or SHIPPED status are cancelled; stock is restored automatically.
    Rejected with 400 if any of the merchant's items is already DELIVERED, or if nothing is cancellable.
    Order.status becomes CANCELLED only if, after this call, every item in the order is CANCELLED
    (other merchants' items keep the order alive — admin handles partial orders).
    """
    )
    @PreAuthorize("hasRole('MERCHANT')")
    public ResponseEntity<OrderResponse> cancelMerchantOrder(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID orderId,
            @Valid @RequestBody CancelMerchantOrderRequest request) {
        log.info("Merchant: {} cancelling whole order: {}", principal.merchantId(), orderId);
        OrderResponse response = orderService.cancelMerchantOrder(
                orderId, principal.merchantId(), request.getReason());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/merchant/customers/{customerId}/orders")
    @Operation(summary = "Get customer's orders for this merchant",
            description = "Get all orders from a specific customer for the authenticated merchant")
    @PreAuthorize("hasRole('MERCHANT')")
    public ResponseEntity<Page<OrderResponse>> getCustomerOrdersForMerchant(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID customerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        log.info("Getting orders for customer: {} from merchant: {}", customerId, principal.merchantId());
        OrderFilterRequest filter = OrderFilterRequest.builder()
                .customerId(customerId)
                .build();
        Page<OrderResponse> orders = orderService.getMerchantOrders(
                principal.merchantId(), filter, page, size);
        return ResponseEntity.ok(orders);
    }

    // ==================== ADMIN ENDPOINTS ====================

    @GetMapping("/admin")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Get all orders (Admin)",
            description = "Get all orders in the system with filters - Admin only")
    public ResponseEntity<Page<OrderResponse>> getAllOrders(
            @Valid OrderFilterRequest filter,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        log.info("Admin getting all orders with filters");
        Page<OrderResponse> orders = orderService.getAllOrders(filter, page, size);
        return ResponseEntity.ok(orders);
    }

    @PutMapping("/admin/{orderId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update order status (Admin)",
            description = "Update the status of any order as an admin")
    public ResponseEntity<OrderResponse> updateOrderStatusByAdmin(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID orderId,
            @Valid @RequestBody OrderUpdateRequest request) {
        UUID adminId = principal.userId();
        log.info("Admin: {} updating order: {} status to: {}", adminId, orderId, request.getStatus());
        OrderResponse updatedOrder = orderService.updateOrderStatus(
                orderId, adminId, request, true);
        return ResponseEntity.ok(updatedOrder);
    }

    @PostMapping("/admin/bulk")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Bulk update orders (Admin)",
            description = "Update multiple orders at once - Admin only")
    public ResponseEntity<List<OrderResponse>> bulkUpdateOrders(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid @RequestBody BulkOrderUpdateRequest request) {
        UUID adminId = principal.userId();
        log.info("Admin: {} bulk updating {} orders", adminId, request.getOrderIds().size());
        List<OrderResponse> updatedOrders = orderService.bulkUpdateOrders(request, adminId);
        return ResponseEntity.ok(updatedOrders);
    }

    @GetMapping("/admin/attention")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Get orders requiring attention (Admin)",
            description = "Get orders that need admin review or action")
    public ResponseEntity<List<OrderResponse>> getOrdersRequiringAttention() {
        log.info("Admin getting orders requiring attention");
        List<OrderResponse> orders = orderService.getOrdersRequiringAttention();
        return ResponseEntity.ok(orders);
    }

    @GetMapping("/admin/statistics")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Get system-wide order statistics (Admin)",
            description = "Get comprehensive order statistics for the entire system")
    public ResponseEntity<SystemOrderStats> getSystemStats() {
        log.info("Admin getting system-wide order statistics");
        SystemOrderStats stats = orderService.getSystemOrderStats();
        return ResponseEntity.ok(stats);
    }

    @GetMapping("/admin/merchant-revenue")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Get merchant revenue ranking (Admin)",
            description = "Total revenue per merchant across every non-cancelled order item, " +
                    "sorted highest to lowest. Shared by the sales-manager dashboard and the " +
                    "admin statistics screen. merchantIds/startDate/endDate are all optional — " +
                    "omit them to get the unfiltered, all-time, all-merchants ranking.")
    public ResponseEntity<MerchantRevenueResponse> getMerchantRevenueRanking(
            @RequestParam(required = false) List<UUID> merchantIds,
            @RequestParam(required = false) OffsetDateTime startDate,
            @RequestParam(required = false) OffsetDateTime endDate) {
        log.info("Getting merchant revenue ranking (merchantIds={}, startDate={}, endDate={})",
                merchantIds, startDate, endDate);
        return ResponseEntity.ok(orderService.getMerchantRevenueRanking(merchantIds, startDate, endDate));
    }

    @GetMapping("/admin/merchant-payment-split")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Get merchant payment split ranking (Admin)",
            description = "CARD vs INSTALLMENT revenue ratio for every merchant. merchantIds/" +
                    "startDate/endDate are all optional — omit them for the unfiltered ranking.")
    public ResponseEntity<MerchantPaymentSplitResponse> getMerchantPaymentSplitRanking(
            @RequestParam(required = false) List<UUID> merchantIds,
            @RequestParam(required = false) OffsetDateTime startDate,
            @RequestParam(required = false) OffsetDateTime endDate) {
        log.info("Getting merchant payment split ranking (merchantIds={}, startDate={}, endDate={})",
                merchantIds, startDate, endDate);
        return ResponseEntity.ok(orderService.getMerchantPaymentSplitRanking(merchantIds, startDate, endDate));
    }

    @GetMapping("/admin/merchant-status-breakdown")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Get merchant order status breakdown (Admin)",
            description = "Order counts (New/Processing/Delivered/Cancelled) per merchant. " +
                    "merchantIds/startDate/endDate are all optional — omit them for the " +
                    "unfiltered breakdown.")
    public ResponseEntity<MerchantStatusBreakdownResponse> getMerchantStatusBreakdown(
            @RequestParam(required = false) List<UUID> merchantIds,
            @RequestParam(required = false) OffsetDateTime startDate,
            @RequestParam(required = false) OffsetDateTime endDate) {
        log.info("Getting merchant status breakdown (merchantIds={}, startDate={}, endDate={})",
                merchantIds, startDate, endDate);
        return ResponseEntity.ok(orderService.getMerchantStatusBreakdown(merchantIds, startDate, endDate));
    }

    @GetMapping("/admin/merchant-order-count")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Get merchant order count ranking (Admin)",
            description = "Total order count per merchant (excluding cancelled items), " +
                    "sorted highest to lowest. merchantIds/startDate/endDate are all optional — " +
                    "omit them for the unfiltered ranking.")
    public ResponseEntity<MerchantOrderCountResponse> getMerchantOrderCountRanking(
            @RequestParam(required = false) List<UUID> merchantIds,
            @RequestParam(required = false) OffsetDateTime startDate,
            @RequestParam(required = false) OffsetDateTime endDate) {
        log.info("Getting merchant order count ranking (merchantIds={}, startDate={}, endDate={})",
                merchantIds, startDate, endDate);
        return ResponseEntity.ok(orderService.getMerchantOrderCountRanking(merchantIds, startDate, endDate));
    }

    // ======================== Captain Assignment =============
    @PatchMapping("/assign-captain")
    @PreAuthorize("hasRole('MERCHANT') and @merchantSecurity.isOwner(authentication, #request.merchantId)")
    @Operation(
            summary = "Assign captain to order (Merchant)",
            description = """
        Merchant assigns a captain to a specific order.
        The captain will be assigned to all (non-cancelled) OrderItems of this order
        that belong to this merchant.
        """
    )
    public ResponseEntity<String > assignCaptainToOrder(
            @RequestBody AssignCaptainRequest request
    ) {
        return ResponseEntity.ok(orderService.assignCaptainToOrder(request.getMerchantId(), request.getOrderId(), request.getCaptainPhone()));
    }

    @PatchMapping("/merchant/{merchantId}/order/{orderId}/captain/remove")
    @PreAuthorize("hasRole('MERCHANT') and @merchantSecurity.isOwner(authentication, #merchantId)")
    @Operation(
            summary = "Remove captain from order (Merchant)",
            description = """
        Merchant removes the assigned captain from a specific order.
        This will unassign the captain from all OrderItems of this order
        that belong to this merchant.
        """
    )
    public ResponseEntity<Void> removeCaptainFromOrder(
            @PathVariable UUID merchantId,
            @PathVariable UUID orderId) {
        log.info("Merchant: {} removing captain from order: {}", merchantId, orderId);
        orderService.removeCaptainFromOrder(merchantId, orderId);
        return ResponseEntity.ok().build();
    }


    @PostMapping("/confirm-delivery")
    @PreAuthorize("hasRole('DOCTOR')")
    public OrderResponse confirmDelivery(
            @RequestBody ConfirmDeliveryRequest request,
            @AuthenticationPrincipal DocStorePrincipal principal) {
        return orderService.confirmMerchantDelivery(request.getQrPayload(), principal.userId());
    }
}
