package com.qicard.docstore.modules.orders.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.catalog.entity.Product;
import com.qicard.docstore.modules.catalog.entity.ProductUnit;
import com.qicard.docstore.modules.catalog.repository.ProductRepository;
import com.qicard.docstore.modules.catalog.repository.ProductUnitRepository;
import com.qicard.docstore.modules.orders.dto.OrderStats;
import com.qicard.docstore.modules.orders.dto.SystemOrderStats;
import com.qicard.docstore.modules.orders.dto.request.*;
import com.qicard.docstore.modules.orders.dto.response.*;
import com.qicard.docstore.modules.orders.entity.Order;
import com.qicard.docstore.modules.orders.entity.OrderItem;
import com.qicard.docstore.modules.orders.entity.OrderTimeline;
import com.qicard.docstore.modules.orders.enums.ActorRole;
import com.qicard.docstore.modules.orders.enums.OrderItemStatus;
import com.qicard.docstore.modules.orders.enums.OrderStatus;
import com.qicard.docstore.modules.orders.enums.TimelineEventType;
import com.qicard.docstore.modules.orders.mapper.OrderMapper;
import com.qicard.docstore.modules.orders.repository.OrderItemRepository;
import com.qicard.docstore.modules.orders.repository.OrderRepository;
import com.qicard.docstore.modules.orders.repository.OrderTimelineRepository;
import com.qicard.docstore.modules.orders.utils.QrPayloadCodec;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import com.qicard.docstore.modules.streaming.service.DashboardEventBus;
import com.qicard.docstore.modules.streaming.service.OrderTimelineStream;
import com.qicard.docstore.modules.wallet.services.SettlementService;
import com.qicard.docstore.infrastructure.push.PushNotificationService;
import com.qicard.docstore.modules.users.entity.Address;
import com.qicard.docstore.modules.users.entity.Captain;
import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.repository.AddressRepository;
import com.qicard.docstore.modules.users.repository.CaptainRepository;
import com.qicard.docstore.modules.users.repository.MerchantRepository;
import com.qicard.docstore.modules.users.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderTimelineRepository orderTimelineRepository;
    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final ProductRepository productRepository;
    private final ProductUnitRepository productUnitRepository;
    private final MerchantRepository merchantRepository;
    private final CaptainRepository captainRepository;
    private final CartService cartService;
    private final OrderCodeGenerator orderCodeGenerator;
    private final OrderMapper orderMapper;
    private final DashboardEventBus eventBus;
    private final OrderTimelineStream timelineStream;
    private final SettlementService settlementService;
    private final PushNotificationService pushNotificationService;

    // ==================== USER ORDER OPERATIONS ====================

    /**
     * Reserves the next order number, for the app to send back as the idempotency key when it
     * creates the order.
     *
     * <p>The number has to come from here rather than from the device: it is only 5 characters,
     * so uniqueness across the whole system comes from the {@code order_code_seq} sequence, and
     * a client has no way to pick a value that is guaranteed never to have been used.
     *
     * <p>Reserving is free — a number that is never used up is simply skipped, the same as one
     * burned by a rolled-back order.
     */
    public String nextOrderCode() {
        String code = orderCodeGenerator.next();
        log.debug("Reserved order code {}", code);
        return code;
    }

    /**
     * Creates a new order from the doctor's active cart.
     */
    @Transactional
    public OrderResponse createOrder(UUID doctorId, CreateOrderRequest request) {
        return createOrder(doctorId, request, null, null);
    }

    /**
     * Same as {@link #createOrder(UUID, CreateOrderRequest)}, but also stamps the order with
     * AQSATI's own installment/operation reference — used only by the installment-confirm flow,
     * once AQSATI's CreateInstallment call has already succeeded.
     */
    @Transactional
    public OrderResponse createOrder(UUID doctorId, CreateOrderRequest request,
                                     String aqsatiInstallmentId, String aqsatiOperationId) {
        log.info("Creating order: doctor={} paymentType={} idempotencyKey={} aqsatiInstallment={}",
                doctorId, request.getPaymentType(), request.getIdempotencyKey(), aqsatiInstallmentId != null);

        // 1. Check idempotency — scoped to this doctor, since the key comes from their device
        if (request.getIdempotencyKey() != null && !request.getIdempotencyKey().isEmpty()) {
            Optional<Order> existingOrder = orderRepository
                    .findByIdempotencyKeyAndUserId(request.getIdempotencyKey(), doctorId);
            if (existingOrder.isPresent()) {
                log.info("Returning existing order for idempotency key: {}", request.getIdempotencyKey());
                return orderMapper.toOrderResponse(existingOrder.get());
            }
        }

        // 2. Validate cart before checkout
        CartValidationResponse validation = cartService.validateCart(doctorId);
        if (!validation.valid()) {
            log.warn("Order rejected — cart invalid: doctor={} priceChanges={} outOfStock={}",
                    doctorId, validation.priceChanges().size(), validation.outOfStockItems().size());
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.INVALID_CART_DATA,
                    "Cart is not valid for checkout. Price changes: " + validation.priceChanges() +
                            ", Out of stock: " + validation.outOfStockItems() + ""
            );
        }

        // 3. Get user and address
        User doctor = userRepository.findById(doctorId)
                .orElseThrow(() -> {
                    String notFoundMsg = "User not found: " + doctorId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                });

        Address address = addressRepository.findById(request.getAddressId())
                .orElseThrow(() -> {
                    String notFoundMsg = "Address not found: " + request.getAddressId();
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.ADDRESS_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ADDRESS_NOT_FOUND, notFoundMsg);
                });

        if (!address.getUser().getId().equals(doctorId)) {
            log.warn("Order rejected — address does not belong to user: doctor={} address={}", doctorId, request.getAddressId());
            throw new DocStoreException(
                    HttpStatus.FORBIDDEN,
                    ApiErrorCodes.FORBIDDEN,
                    "Address does not belong to the user"
            );
        }

        // 4. Get active cart
        CartResponse cartResponse = cartService.getCart(doctorId);
        if (cartResponse.merchantGroups() == null || cartResponse.merchantGroups().isEmpty()) {
            log.warn("Order rejected — cart is empty: doctor={}", doctorId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.INVALID_CART_DATA,
                    "Cannot create order from empty cart"
            );
        }

        // 5. Create order
        Order order = Order.builder()
                .user(doctor)
                .status(OrderStatus.NEW)
                .address(address)
                .paymentType(request.getPaymentType())
                // A key the app reserved via nextOrderCode() — or a fresh one when the client
                // sent none, which costs that request its retry protection but never its
                // order number.
                .idempotencyKey(request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank()
                        ? request.getIdempotencyKey()
                        : orderCodeGenerator.next())
                .totalAmount(cartResponse.grandTotal())
                .aqsatiInstallmentId(aqsatiInstallmentId)
                .aqsatiOperationId(aqsatiOperationId)
                .items(new ArrayList<>())
                .timeline(new ArrayList<>())
                .build();

        Order savedOrder = orderRepository.save(order);
        log.debug("Order header persisted: order={} doctor={} total={} merchants={}",
                savedOrder.getId(), doctorId, cartResponse.grandTotal(), cartResponse.merchantGroups().size());

        // 6. Create order items from cart items
        List<OrderItem> orderItems = new ArrayList<>();
        for (CartMerchantGroupResponse merchantGroup : cartResponse.merchantGroups()) {
            for (CartItemResponse cartItem : merchantGroup.items()) {
                Product product = productRepository.findById(cartItem.productId())
                        .orElseThrow(() -> {
                            String notFoundMsg = "Product not found: " + cartItem.productId();
                            log.warn("Lookup failed [{}]: {}", ApiErrorCodes.PRODUCT_NOT_FOUND, notFoundMsg);
                            return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.PRODUCT_NOT_FOUND, notFoundMsg);
                        });

                ProductUnit productUnit = productUnitRepository.findById(cartItem.productUnitId())
                        .orElseThrow(() -> {
                            String notFoundMsg = "Product unit not found: " + cartItem.productUnitId();
                            log.warn("Lookup failed [{}]: {}", ApiErrorCodes.PRODUCT_UNIT_NOT_FOUND, notFoundMsg);
                            return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.PRODUCT_UNIT_NOT_FOUND, notFoundMsg);
                        });

                // Verify stock again (double-check)
                if (productUnit.getQuantityInStock() < cartItem.qty()) {
                    log.warn("Order rejected — insufficient stock at checkout: doctor={} productUnit={} requested={} available={}",
                            doctorId, productUnit.getId(), cartItem.qty(), productUnit.getQuantityInStock());
                    throw new DocStoreException(
                            HttpStatus.CONFLICT,
                            ApiErrorCodes.INSUFFICIENT_STOCK,
                            String.format("Insufficient stock for product: %s. Available: %d, Requested: %d",
                                    product.getNameEn(), productUnit.getQuantityInStock(), cartItem.qty())
                    );
                }


                // Reserve stock
                log.debug("Reserving stock: productUnit={} qty={} stockBefore={}",
                        productUnit.getId(), cartItem.qty(), productUnit.getQuantityInStock());
                productUnit.setQuantityInStock(productUnit.getQuantityInStock() - cartItem.qty());
                productUnitRepository.save(productUnit);
                eventBus.publishStockChanged(productUnit);

                // Merchant
                Merchant merchant = Merchant.builder().build();
                merchant.setId(merchantGroup.merchantId());


                OrderItem orderItem = OrderItem.builder()
                        .order(savedOrder)
                        .merchant(merchant)
                        .product(product)
                        .productUnit(productUnit)
                        .qty(cartItem.qty())
                        .unitPrice(cartItem.snapshotPrice())
                        .discountPrice(BigDecimal.ZERO)
                        .status(OrderItemStatus.NEW)
                        .paymentType(cartItem.paymentType()!=null?cartItem.paymentType(): PaymentType.CARD)
                        .installmentType(cartItem.installmentType())
                        .installmentPrice(cartItem.installmentPrice())
                        .installmentMonths(cartItem.installmentMonths())
                        .build();

                // Freeze the commission/net settlement snapshot now, using today's config rates —
                // future rate changes must never move this item's numbers retroactively. Also
                // validates the 36-months plan's month count.
                settlementService.freezeItemFinancials(orderItem);

                orderItems.add(orderItem);
            }
        }

        orderItemRepository.saveAll(orderItems);
        savedOrder.setItems(orderItems);
        log.debug("Order items persisted: order={} items={}", savedOrder.getId(), orderItems.size());

        // Publish a scoped "order.created" event per merchant group — each merchant's
        // subscribers (and the global/admin feed) get their own full order view.
        for (CartMerchantGroupResponse merchantGroup : cartResponse.merchantGroups()) {
            eventBus.publishOrderCreated(
                    merchantGroup.merchantId(),
                    orderMapper.toMerchantOrderResponse(savedOrder, merchantGroup.merchantId())
            );
        }

        // 7. Add timeline entry
        recordTimeline(savedOrder, TimelineEventType.ORDER_CREATED, OrderStatus.NEW,
                ActorRole.DOCTOR, doctor, userLabel(doctor),
                request.getNote() != null ? request.getNote() : "Order created from cart");

        // 8. Clear the cart after successful order creation
        cartService.clearCart(cartResponse.cartId());

        log.info("Order created successfully with ID: {} doctor={} items={} total={} paymentType={}",
                savedOrder.getId(), doctorId, savedOrder.getItems().size(), savedOrder.getTotalAmount(),
                request.getPaymentType());
        return orderMapper.toOrderResponse(savedOrder);
    }

    /**
     * Gets an order by ID for a specific user.
     */
    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID doctorId, UUID orderId) {
        log.debug("Fetching order: doctor={} order={}", doctorId, orderId);
        Order order = orderRepository.findByIdAndUserId(orderId, doctorId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Order not found: " + orderId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                });

        return orderMapper.toOrderResponse(order);
    }

    /**
     * Returns the full, chronologically-ordered timeline for an order.
     *
     * <p>Backs {@code GET /orders/{orderId}/timeline}. Queries the timeline table directly
     * (rather than walking the {@link Order} graph) so it stays cheap and never risks a
     * {@code LazyInitializationException} on a lazily-loaded collection. Clients load this once as
     * the initial snapshot, then subscribe to the SSE stream for live appends, de-duplicating by
     * {@link OrderResponse.TimelineEntry#getId()}.
     */
    @Transactional(readOnly = true)
    public List<OrderResponse.TimelineEntry> getOrderTimeline(UUID orderId, DocStorePrincipal principal) {
        log.debug("Fetching timeline: order={}", orderId);
        assertCanAccessOrderTimeline(orderId, principal);
        return orderTimelineRepository.findByOrderIdOrderByOccurredAtAsc(orderId).stream()
                .map(orderMapper::toTimelineEntry)
                .collect(Collectors.toList());
    }

    /** Prevent IDOR on both the timeline snapshot endpoint and its live SSE stream. */
    public void assertCanAccessOrderTimeline(UUID orderId, DocStorePrincipal principal) {
        if (!orderRepository.existsById(orderId)) {
            throw new DocStoreException(
                    HttpStatus.NOT_FOUND,
                    ApiErrorCodes.ORDER_NOT_FOUND,
                    "Order not found: " + orderId
            );
        }

        boolean allowed = switch (principal.role()) {
            case ADMIN, SUPPORT -> true;
            case DOCTOR -> orderRepository.existsByIdAndUserId(orderId, principal.userId());
            case MERCHANT -> principal.merchantId() != null
                    && orderItemRepository.existsByOrderIdAndMerchantId(orderId, principal.merchantId());
            default -> false;
        };
        if (!allowed) {
            // Hide whether another user's order exists.
            throw new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ORDER_NOT_FOUND, "Order not found");
        }
    }

    /**
     * Recent timeline feed for a dashboard, newest → oldest.
     *
     * <p>Backs {@code GET /orders/timeline}. When {@code merchantId} is given, returns entries across
     * every order that merchant participates in (merchant dashboard); when null, returns entries
     * across all orders (admin/global dashboard). {@code size} caps the most-recent entries. Clients
     * load this as the initial snapshot, then receive live {@code order.timeline_appended} events on
     * the existing {@code GET /stream/dashboard} stream, de-duplicating by entry id.
     */
    @Transactional(readOnly = true)
    public List<OrderResponse.TimelineEntry> getTimelineFeed(UUID merchantId, int size) {
        log.debug("Fetching timeline feed: merchant={} size={}", merchantId, size);
        Pageable pageable = PageRequest.of(0, Math.max(1, size));
        List<OrderTimeline> rows = (merchantId != null)
                ? orderTimelineRepository.findMerchantFeed(merchantId, pageable)
                : orderTimelineRepository.findGlobalFeed(pageable);
        return rows.stream()
                .map(orderMapper::toTimelineEntry)
                .collect(Collectors.toList());
    }

    /**
     * Gets all orders for a user with pagination.
     */
    @Transactional(readOnly = true)
    public List<OrderResponse> getUserOrders(UUID doctorId, int page, int size) {
        log.debug("Fetching orders for doctor: doctor={} page={} size={}", doctorId, page, size);
        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());

        Page<Object[]> idsRaw = orderRepository.findUserOrderIdsWithFilters(
                doctorId,
                null,   // statuses — not filtered in this method's current signature
                null,   // startDate
                null,   // endDate
                pageable);

        List<UUID> orderIds = idsRaw.getContent().stream()
                .map(row -> (UUID) row[0])
                .toList();

        if (orderIds.isEmpty()) {
            return Collections.emptyList();
        }

        List<Order> fullOrders = orderRepository.findAllWithDetailsByIds(orderIds);

        Map<UUID, Order> byId = fullOrders.stream()
                .collect(Collectors.toMap(Order::getId, Function.identity()));

        return orderIds.stream()
                .map(byId::get)
                .map(orderMapper::toOrderResponse)
                .collect(Collectors.toList());
    }
    /**
     * Cancels an order (only if it's in CONFIRMED or PROCESSING status).
     */
    @Transactional
    public OrderResponse cancelOrder(UUID doctorId, UUID orderId, String reason) {
        log.info("Doctor {} cancelling order {}", doctorId, orderId);
        Order order = orderRepository.findByIdAndUserId(orderId, doctorId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Order not found: " + orderId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                });

        if (order.getStatus() != OrderStatus.NEW && order.getStatus() != OrderStatus.PROCESSING) {
            log.warn("Cancel rejected — order not cancellable: order={} doctor={} status={}",
                    orderId, doctorId, order.getStatus());
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.INVALID_STATUS_TRANSITION,
                    String.format("Cannot cancel order in status: %s. Only CONFIRMED or PROCESSING orders can be cancelled.",
                            order.getStatus())
            );
        }

        order.setStatus(OrderStatus.CANCELLED);
        order.setUpdatedAt(OffsetDateTime.now());

        // Restore stock for cancelled order
        for (OrderItem item : order.getItems()) {
            ProductUnit productUnit = item.getProductUnit();
            productUnit.setQuantityInStock(productUnit.getQuantityInStock() + item.getQty());
            productUnitRepository.save(productUnit);
            eventBus.publishStockChanged(productUnit);

            // Update item status
            item.setStatus(OrderItemStatus.CANCELLED);
            orderItemRepository.save(item);
            eventBus.publishOrderStatusChanged(item.getMerchant().getId(), item.getId(), OrderItemStatus.CANCELLED,
                    orderMapper.toMerchantOrderResponse(order, item.getMerchant().getId()));
        }

        // Add timeline entry
        User canceller = order.getUser();
        recordTimeline(order, TimelineEventType.ORDER_CANCELLED, OrderStatus.CANCELLED,
                ActorRole.DOCTOR, canceller, userLabel(canceller),
                reason != null ? reason : "Order cancelled by user");

        Order savedOrder = orderRepository.save(order);
        log.info("Order cancelled: order={} doctor={} items={} (stock restored)",
                orderId, doctorId, order.getItems().size());

        return orderMapper.toOrderResponse(savedOrder);
    }

    // ==================== MERCHANT ORDER OPERATIONS ====================

    @Transactional(readOnly = true)
    public Page<OrderResponse> getMerchantOrders(UUID merchantId,
                                                 OrderFilterRequest filter,
                                                 int page,
                                                 int size) {
        log.info("Fetching orders for merchant: {}", merchantId);

        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Merchant not found: " + merchantId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.MERCHANT_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.MERCHANT_NOT_FOUND, notFoundMsg);
                });

        Pageable pageable = PageRequest.of(page, size,
                Sort.by(filter.getSortBy() != null ? filter.getSortBy() : "createdAt").descending());

        // Step 1: cheap ID-only query, all filters in one place
        Page<Object[]> idsRawPage = orderRepository.findMerchantOrderIdsWithFilters(
                merchantId,
                filter.getOrderId(),
                filter.getCustomerId(),
                (filter.getStatuses() != null && !filter.getStatuses().isEmpty()) ? filter.getStatuses() : null,
                filter.getStartDate(),
                filter.getEndDate(),
                pageable
        );

        List<UUID> orderIds = idsRawPage.getContent().stream()
                .map(row -> (UUID) row[0])
                .toList();

        if (orderIds.isEmpty()) {
            log.debug("No orders matched the filters (page={}, size={})", page, size);
            return Page.empty(pageable);
        }

        // Step 2: one batched fetch-join query for the full graph
        List<Order> fullOrders = orderRepository.findAllWithDetailsByIds(orderIds);

        // Preserve original page order — JPQL IN-clause does not guarantee row order
        Map<UUID, Order> byId = fullOrders.stream()
                .collect(Collectors.toMap(Order::getId, Function.identity()));
        List<Order> ordered = orderIds.stream()
                .map(byId::get)
                .toList();

        Page<Order> orders = new PageImpl<>(ordered, pageable, idsRawPage.getTotalElements());
        log.debug("Merchant {} orders page: page={} size={} returned={} total={}",
                merchantId, page, size, ordered.size(), idsRawPage.getTotalElements());

        return orders.map(order -> orderMapper.toMerchantOrderResponse(order, merchantId));
    }

    /**
     * Get merchant order statistics
     */
    @Transactional(readOnly = true)
    public OrderStats getMerchantOrderStats(UUID merchantId) {
        log.info("Getting order statistics for merchant: {}", merchantId);

        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Merchant not found: " + merchantId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.MERCHANT_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.MERCHANT_NOT_FOUND, notFoundMsg);
                });

        long totalOrders = orderRepository.countByMerchantId(merchantId);

        Map<OrderStatus, Long> statusCounts = new HashMap<>();
        for (OrderStatus status : OrderStatus.values()) {
            long count = orderRepository.countByMerchantIdAndStatus(merchantId, status);
            statusCounts.put(status, count);
        }

        // Get orders from last 30 days
        OffsetDateTime thirtyDaysAgo = OffsetDateTime.now().minusDays(30);
        Pageable pageable = PageRequest.of(0, Integer.MAX_VALUE);
        Page<Order> recentOrders = orderRepository.findByMerchantIdAndDateRange(
                merchantId, thirtyDaysAgo, OffsetDateTime.now(), pageable);

        BigDecimal revenueLast30Days = recentOrders.getContent().stream()
                .map(order -> {
                    // Calculate merchant's portion of the order
                    return order.getItems().stream()
                            .filter(item -> item.getMerchant().getId().equals(merchantId))
                            .map(item -> item.getUnitPrice()
                                    .multiply(BigDecimal.valueOf(item.getQty()))
                                    .subtract(item.getDiscountPrice()))
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        log.debug("Merchant {} stats: totalOrders={} revenueLast30Days={}", merchantId, totalOrders, revenueLast30Days);
        return OrderStats.builder()
                .merchantId(merchantId)
                .merchantName(merchant.getStoreName())
                .totalOrders(totalOrders)
                .statusCounts(statusCounts)
                .revenueLast30Days(revenueLast30Days)
                .build();
    }

    /**
     * Custom date ranges wider than this are rejected. Kept small (a week) so the chart never
     * has to cram more daily bars than it has room to label legibly.
     */
    private static final int MAX_CUSTOM_RANGE_DAYS = 10;

    /** Bucket granularity for a given fixed period — "day"/"week"/"month". */
    private static String bucketUnitFor(String normalizedPeriod) {
        return switch (normalizedPeriod) {
            case "weekly" -> "week";
            case "monthly", "6months", "9months", "12months" -> "month";
            default -> "day";
        };
    }

    /** Number of buckets for a given fixed period. */
    private static int bucketCountFor(String normalizedPeriod) {
        return switch (normalizedPeriod) {
            case "weekly" -> 4;       // "1 month" view: ~4 weekly bars
            case "monthly" -> 3;      // "3 months" view
            case "6months" -> 6;
            case "9months" -> 9;
            case "12months" -> 12;
            default -> 7;             // "daily" — last 7 days
        };
    }

    private static final Set<String> VALID_SALES_CHART_PERIODS =
            Set.of("daily", "weekly", "monthly", "6months", "9months", "12months");

    /**
     * Sales-over-time chart for the merchant dashboard, bucketed by day/week/month.
     * period is one of: daily (last 7 days, 7 daily bars), weekly (last month, ~4 weekly bars),
     * monthly (last 3 months, 3 monthly bars), 6months/9months/12months (6/9/12 monthly bars) —
     * matching the dashboard's period toggle. Every bucket in the window is returned (zero-filled)
     * so the chart always has a fixed number of bars regardless of how many days actually had sales.
     * <p>
     * If rangeStart/rangeEnd are both supplied, they override period entirely: the chart is
     * bucketed daily across exactly that custom range (max {@value #MAX_CUSTOM_RANGE_DAYS} days)
     * instead of the fixed period windows above.
     */
    @Transactional(readOnly = true)
    public SalesChartResponse getMerchantSalesChart(UUID merchantId, String period,
                                                    OffsetDateTime rangeStart, OffsetDateTime rangeEnd) {
        if ((rangeStart == null) != (rangeEnd == null)) {
            log.warn("Sales chart rejected — only one of startDate/endDate supplied: merchant={}", merchantId);
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.INVALID_FILTER_PARAMS,
                    "startDate and endDate must be provided together");
        }
        boolean customRange = rangeStart != null;
        if (customRange && rangeStart.isAfter(rangeEnd)) {
            log.warn("Sales chart rejected — startDate after endDate: merchant={} start={} end={}", merchantId, rangeStart, rangeEnd);
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.INVALID_FILTER_PARAMS,
                    "startDate must not be after endDate");
        }
        if (customRange && java.time.temporal.ChronoUnit.DAYS.between(rangeStart, rangeEnd) > MAX_CUSTOM_RANGE_DAYS) {
            log.warn("Sales chart rejected — custom range too wide: merchant={} start={} end={}", merchantId, rangeStart, rangeEnd);
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.INVALID_FILTER_PARAMS,
                    "Custom date range can't span more than " + MAX_CUSTOM_RANGE_DAYS + " days");
        }

        String normalizedPeriod = customRange
                ? "daily"
                : (period != null && VALID_SALES_CHART_PERIODS.contains(period.toLowerCase())
                ? period.toLowerCase()
                : "daily");
        String bucketUnit = bucketUnitFor(normalizedPeriod);
        log.debug("Sales chart: merchant={} requestedPeriod={} period={} bucketUnit={} customRange={}",
                merchantId, period, normalizedPeriod, bucketUnit, customRange);

        OffsetDateTime now = OffsetDateTime.now();
        List<LocalDate> bucketStarts = new ArrayList<>();

        if (customRange) {
            LocalDate d = rangeStart.toLocalDate();
            LocalDate last = rangeEnd.toLocalDate();
            while (!d.isAfter(last)) {
                bucketStarts.add(d);
                d = d.plusDays(1);
            }
        } else {
            int count = bucketCountFor(normalizedPeriod);
            for (int i = count - 1; i >= 0; i--) {
                LocalDate bucketStart = switch (bucketUnit) {
                    case "week" -> now.toLocalDate().minusWeeks(i).with(java.time.DayOfWeek.MONDAY);
                    case "month" -> now.toLocalDate().minusMonths(i).withDayOfMonth(1);
                    default -> now.toLocalDate().minusDays(i);
                };
                bucketStarts.add(bucketStart);
            }
        }

        OffsetDateTime queryStart = customRange
                ? rangeStart
                : bucketStarts.get(0).atStartOfDay().atOffset(now.getOffset());
        OffsetDateTime queryEnd = customRange ? rangeEnd : now;
        List<Object[]> rows = orderRepository.findMerchantSalesRowsByDateRange(merchantId, queryStart, queryEnd);
        log.debug("Sales chart rows: merchant={} from={} to={} rows={}", merchantId, queryStart, queryEnd, rows.size());

        Map<LocalDate, BigDecimal> totalsByBucketStart = new LinkedHashMap<>();
        for (LocalDate bucketStart : bucketStarts) {
            totalsByBucketStart.put(bucketStart, BigDecimal.ZERO);
        }

        String rowBucketUnit = customRange ? "day" : bucketUnit;
        for (Object[] row : rows) {
            OffsetDateTime createdAt = (OffsetDateTime) row[0];
            BigDecimal unitPrice = (BigDecimal) row[1];
            int qty = (Integer) row[2];
            BigDecimal discountPrice = (BigDecimal) row[3];
            BigDecimal lineAmount = unitPrice.multiply(BigDecimal.valueOf(qty)).subtract(discountPrice);

            LocalDate createdDate = createdAt.toLocalDate();
            LocalDate bucketStart = switch (rowBucketUnit) {
                case "week" -> createdDate.with(java.time.DayOfWeek.MONDAY);
                case "month" -> createdDate.withDayOfMonth(1);
                default -> createdDate;
            };

            totalsByBucketStart.merge(bucketStart, lineAmount, BigDecimal::add);
        }

        DateTimeFormatter labelFormatter = "month".equals(bucketUnit)
                ? DateTimeFormatter.ofPattern("yyyy-MM")
                : DateTimeFormatter.ISO_LOCAL_DATE;

        List<SalesChartPointResponse> points = bucketStarts.stream()
                .map(bucketStart -> SalesChartPointResponse.builder()
                        .label(bucketStart.format(labelFormatter))
                        .amount(totalsByBucketStart.getOrDefault(bucketStart, BigDecimal.ZERO))
                        .build())
                .collect(Collectors.toList());

        return SalesChartResponse.builder().points(points).build();
    }

    /**
     * CARD vs INSTALLMENT revenue split (as ratios summing to ~1.0) for the merchant dashboard's
     * payment-split card, computed over all of the merchant's non-cancelled order items.
     */
    @Transactional(readOnly = true)
    public PaymentSplitResponse getMerchantPaymentSplit(UUID merchantId) {
        log.debug("Payment split: merchant={}", merchantId);
        List<Object[]> rows = orderRepository.findMerchantPaymentSplitRows(merchantId);

        BigDecimal cardTotal = BigDecimal.ZERO;
        BigDecimal installmentTotal = BigDecimal.ZERO;

        for (Object[] row : rows) {
            PaymentType paymentType = (PaymentType) row[0];
            BigDecimal unitPrice = (BigDecimal) row[1];
            int qty = (Integer) row[2];
            BigDecimal discountPrice = (BigDecimal) row[3];
            BigDecimal lineAmount = unitPrice.multiply(BigDecimal.valueOf(qty)).subtract(discountPrice);

            if (paymentType == PaymentType.INSTALLMENT) {
                installmentTotal = installmentTotal.add(lineAmount);
            } else {
                cardTotal = cardTotal.add(lineAmount);
            }
        }

        BigDecimal total = cardTotal.add(installmentTotal);
        double cardRatio = total.compareTo(BigDecimal.ZERO) == 0
                ? 0.0
                : cardTotal.divide(total, 6, RoundingMode.HALF_UP).doubleValue();
        double installmentRatio = total.compareTo(BigDecimal.ZERO) == 0
                ? 0.0
                : installmentTotal.divide(total, 6, RoundingMode.HALF_UP).doubleValue();

        log.debug("Payment split result: merchant={} cardRatio={} installmentRatio={}", merchantId, cardRatio, installmentRatio);
        return PaymentSplitResponse.builder()
                .cardRatio(cardRatio)
                .installmentRatio(installmentRatio)
                .build();
    }

    /**
     * Update order status (for merchant/admin)
     */
    @Transactional
    public OrderResponse updateOrderStatus(UUID orderId, UUID actorId,
                                           OrderUpdateRequest request, boolean isAdmin) {
        log.info("Updating order status: order={} actor={} admin={} requestedStatus={}",
                orderId, actorId, isAdmin, request.getStatus());

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Order not found: " + orderId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                });

        // If not admin, verify merchant owns the items
        if (!isAdmin) {
            boolean merchantHasItems = order.getItems().stream()
                    .anyMatch(item -> item.getMerchant().getId().equals(actorId));
            if (!merchantHasItems) {
                log.warn("Status update rejected — merchant has no items in order: order={} merchant={}", orderId, actorId);
                throw new DocStoreException(
                        HttpStatus.FORBIDDEN,
                        ApiErrorCodes.FORBIDDEN,
                        "Merchant does not have items in this order"
                );
            }
        }

        // Validate status transition
        validateStatusTransition(order.getStatus(), request.getStatus());

        ActorRole actorRole = isAdmin ? ActorRole.ADMIN : ActorRole.MERCHANT;

        // Handle item-level updates
        if (request.getItemUpdate() != null) {
            log.debug("Applying item-level update: order={} item={} status={}", orderId,
                    request.getItemUpdate().getOrderItemId(), request.getItemUpdate().getStatus());
            updateOrderItemStatus(order, request.getItemUpdate(), actorId, actorRole);
        }

        // Update order status
        OrderStatus oldStatus = order.getStatus();
        order.setStatus(request.getStatus());
        order.setUpdatedAt(OffsetDateTime.now());

        // Handle status-specific business logic
        handleStatusChange(order);

        // Doctor-facing "shipped" push notification — fires the first time the order leaves NEW
        notifyIfShipped(order, oldStatus, request.getStatus());

        // Add timeline entry
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Actor not found: " + actorId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                });

        recordTimeline(order, TimelineEventType.ORDER_STATUS_CHANGED, request.getStatus(),
                actorRole, actor, userLabel(actor),
                request.getNote() != null ? request.getNote() :
                        String.format("Order status changed from %s to %s", oldStatus, request.getStatus()));

        Order savedOrder = orderRepository.save(order);
        log.info("Order status updated successfully: order={} {} -> {} actor={}",
                orderId, oldStatus, savedOrder.getStatus(), actorId);

        return orderMapper.toOrderResponse(savedOrder);
    }

    /**
     * Merchant cancels a single item in an order.
     *
     * Rules:
     *   - Item must belong to this merchant.
     *   - Only NEW or SHIPPED items can be cancelled (not DELIVERED/already CANCELLED).
     *   - Order.status is NOT touched — admin decides what to do with a partial order.
     *   - Stock is restored for the cancelled item.
     */
    @Transactional
    public OrderResponse cancelMerchantItem(UUID orderId,
                                            UUID merchantId,
                                            UUID orderItemId,
                                            String reason) {
        log.info("Merchant {} cancelling item {} in order {}", merchantId, orderItemId, orderId);

        // ── 1. Load order ─────────────────────────────────────────────────────
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Order not found: " + orderId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                });

        // ── 2. Load item and verify ownership ─────────────────────────────────
        OrderItem item = order.getItems().stream()
                .filter(i -> i.getId().equals(orderItemId))
                .findFirst()
                .orElseThrow(() -> {
                    String notFoundMsg = "Item not found in order: " + orderItemId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.ORDER_ITEM_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ORDER_ITEM_NOT_FOUND, notFoundMsg);
                });

        if (!item.getMerchant().getId().equals(merchantId)) {
            log.warn("Item cancel rejected — item belongs to another merchant: order={} item={} merchant={}",
                    orderId, orderItemId, merchantId);
            throw new DocStoreException(
                    HttpStatus.FORBIDDEN,
                    ApiErrorCodes.FORBIDDEN,
                    "Item does not belong to this merchant"
            );
        }

        // ── 3. Validate — only NEW or SHIPPED can be cancelled ────────────────
        if (item.getStatus() == OrderItemStatus.DELIVERED
                || item.getStatus() == OrderItemStatus.CANCELLED
//                || item.getStatus() == OrderItemStatus.REFUNDED
        ) {
            log.warn("Item cancel rejected — item in status {}: order={} item={} merchant={}",
                    item.getStatus(), orderId, orderItemId, merchantId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.INVALID_STATUS_TRANSITION,
                    String.format("Cannot cancel item in status: %s", item.getStatus())
            );
        }

        // ── 4. Cancel the item and restore stock ──────────────────────────────
        item.setStatus(OrderItemStatus.CANCELLED);
        item.setCancelReason(reason != null && !reason.isBlank() ? reason.trim() : null);
        orderItemRepository.save(item);
        eventBus.publishOrderStatusChanged(merchantId, item.getId(), OrderItemStatus.CANCELLED,
                orderMapper.toMerchantOrderResponse(order, merchantId));

        ProductUnit productUnit = item.getProductUnit();
        productUnit.setQuantityInStock(productUnit.getQuantityInStock() + item.getQty());
        productUnitRepository.save(productUnit);
        eventBus.publishStockChanged(productUnit);

        // ── 5. Add timeline note (Order.status unchanged) ─────────────────────
        Merchant actor = merchantRepository.findById(merchantId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Merchant user not found: " + merchantId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                });

        String note = String.format("Item '%s' cancelled by merchant. Reason: %s",
                item.getProduct().getNameEn(),
                reason != null ? reason : "No reason provided");


        Optional<OrderItem> nonCANCELLEDItem = order.getItems().stream()
                .filter(i -> i.getStatus() != OrderItemStatus.CANCELLED)
                .findFirst();
        if(!nonCANCELLEDItem.isPresent()){
            log.info("Order {} auto-cancelled — its last active item was cancelled", orderId);
            order.setStatus(OrderStatus.CANCELLED);
        }

        recordTimeline(order, TimelineEventType.ITEM_CANCELLED, order.getStatus(),
                ActorRole.MERCHANT, actor.getUser(), actor.getStoreName(), note);

        Order savedOrder = orderRepository.save(order);
        log.info("Item {} cancelled by merchant {} in order {}", orderItemId, merchantId, orderId);

        return orderMapper.toMerchantOrderResponse(savedOrder, merchantId);
    }

    /**
     * Merchant cancels ALL of his items in an order in one call.
     *
     * Rules:
     *   - A non-blank reason is mandatory.
     *   - The merchant must own at least one item in the order.
     *   - If any of his items is already DELIVERED the request is rejected (nothing is changed).
     *   - NEW / SHIPPED items are cancelled; already-CANCELLED / DELETED_PRODUCT items are left alone.
     *   - Stock is restored for every cancelled item.
     *   - Order.status becomes CANCELLED only when every item in the order is CANCELLED.
     *   - The reason is stored on each cancelled item and in the order timeline.
     */
    @Transactional
    public OrderResponse cancelMerchantOrder(UUID orderId, UUID merchantId, String reason) {
        log.info("Merchant {} cancelling all of his items in order {}", merchantId, orderId);

        // ── 1. Reason is mandatory (the DTO validates too — defence in depth) ─
        String cleanReason = reason == null ? "" : reason.trim();
        if (cleanReason.isEmpty()) {
            log.warn("Merchant order cancel rejected — reason missing: order={} merchant={}", orderId, merchantId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.CANCELLATION_REASON_REQUIRED,
                    "Cancellation reason is required"
            );
        }

        // ── 2. Load order + this merchant's items ─────────────────────────────
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Order not found: " + orderId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                });

        List<OrderItem> merchantItems = order.getItems().stream()
                .filter(i -> i.getMerchant().getId().equals(merchantId))
                .toList();

        if (merchantItems.isEmpty()) {
            log.warn("Rejected — merchant has no active items in order: order={} merchant={}", orderId, merchantId);
            throw new DocStoreException(
                    HttpStatus.FORBIDDEN,
                    ApiErrorCodes.FORBIDDEN,
                    "Merchant does not have items in this order"
            );
        }

        // ── 3. Validate ───────────────────────────────────────────────────────
        if (merchantItems.stream().anyMatch(i -> i.getStatus() == OrderItemStatus.DELIVERED)) {
            log.warn("Merchant order cancel rejected — some items already DELIVERED: order={} merchant={}", orderId, merchantId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.INVALID_STATUS_TRANSITION,
                    "Cannot cancel the order: some of your items are already DELIVERED"
            );
        }

        List<OrderItem> cancellable = merchantItems.stream()
                .filter(i -> i.getStatus() == OrderItemStatus.NEW
                        || i.getStatus() == OrderItemStatus.SHIPPED)
                .toList();

        if (cancellable.isEmpty()) {
            log.warn("Merchant order cancel rejected — nothing cancellable: order={} merchant={}", orderId, merchantId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.INVALID_STATUS_TRANSITION,
                    "No cancellable items: all your items in this order are already cancelled"
            );
        }

        Merchant actor = merchantRepository.findById(merchantId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Merchant user not found: " + merchantId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                });

        // ── 4. Cancel every item + restore stock ──────────────────────────────
        log.debug("Cancelling {} item(s) and restoring stock: order={} merchant={}", cancellable.size(), orderId, merchantId);
        for (OrderItem item : cancellable) {
            item.setStatus(OrderItemStatus.CANCELLED);
            item.setCancelReason(cleanReason);
            orderItemRepository.save(item);

            ProductUnit productUnit = item.getProductUnit();
            productUnit.setQuantityInStock(productUnit.getQuantityInStock() + item.getQty());
            productUnitRepository.save(productUnit);
            eventBus.publishStockChanged(productUnit);
        }

        // ── 5. Order.status → CANCELLED only if nothing active is left ────────
        boolean wholeOrderCancelled = order.getItems().stream()
                .allMatch(i -> i.getStatus() == OrderItemStatus.CANCELLED);
        if (wholeOrderCancelled) {
            order.setStatus(OrderStatus.CANCELLED);
        }
        order.setUpdatedAt(OffsetDateTime.now());

        // ── 6. Live-update dashboards (after ALL items changed, so the payload is consistent)
        var merchantView = orderMapper.toMerchantOrderResponse(order, merchantId);
        for (OrderItem item : cancellable) {
            eventBus.publishOrderStatusChanged(merchantId, item.getId(), OrderItemStatus.CANCELLED, merchantView);
        }

        // ── 7. Timeline ───────────────────────────────────────────────────────
        String note = String.format("Merchant '%s' cancelled %d item(s). Reason: %s",
                actor.getStoreName(), cancellable.size(), cleanReason);

        recordTimeline(order,
                wholeOrderCancelled ? TimelineEventType.ORDER_CANCELLED : TimelineEventType.ITEM_CANCELLED,
                order.getStatus(),
                ActorRole.MERCHANT, actor.getUser(), actor.getStoreName(), note);

        Order savedOrder = orderRepository.save(order);
        log.info("Merchant {} cancelled {} item(s) in order {} (whole order cancelled: {})",
                merchantId, cancellable.size(), orderId, wholeOrderCancelled);

        return orderMapper.toMerchantOrderResponse(savedOrder, merchantId);
    }


    /**
     * Merchant updates the status of ALL his items in a specific order.
     *
     * Status flow (OrderItemStatus):
     *   NEW → SHIPPED   : merchant has prepared and shipped his items to admin
     *   SHIPPED → DELIVERED : merchant's items delivered to admin's hands
     *   NEW/SHIPPED → CANCELLED : merchant cancels his items
     *
     * Auto-promotion of Order.status (OrderStatus):
     *   When any merchant moves his items to SHIPPED and Order.status == NEW
     *     → Order.status becomes PROCESSING
     *   When ALL merchants' items across the entire order are DELIVERED
     *     → Order.status becomes DELIVERED  (admin takes over from here)
     *   When merchant CANCELS and ALL remaining items are CANCELLED
     *     → Order.status becomes CANCELLED
     */
    @Transactional
    public OrderResponse updateMerchantItemsStatus(UUID orderId,
                                                   UUID merchantId,
                                                   MerchantItemStatusRequest request) {
        log.info("Merchant {} updating items in order {} to status {}",
                merchantId, orderId, request.getStatus());

        // ── 1. Load order ─────────────────────────────────────────────────────
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Order not found: " + orderId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                });

        // ── 2. Verify this merchant has items in the order ────────────────────
        List<OrderItem> merchantItems = order.getItems().stream()
                .filter(item -> item.getMerchant().getId().equals(merchantId))
                .collect(Collectors.toList());

        if (merchantItems.isEmpty()) {
            log.warn("Rejected — merchant has no active items in order: order={} merchant={}", orderId, merchantId);
            throw new DocStoreException(
                    HttpStatus.FORBIDDEN,
                    ApiErrorCodes.FORBIDDEN,
                    "Merchant does not have items in this order"
            );
        }

        // ── 3. Validate item status transition for each item ──────────────────
        // Terminal statuses (CANCELLED / DELETED_PRODUCT) are skipped — they
        // can't transition further and must be left untouched by a bulk update.
        for (OrderItem item : merchantItems) {
            if(item.getStatus() == OrderItemStatus.CANCELLED
                    || item.getStatus() == OrderItemStatus.DELETED_PRODUCT
//               || item.getStatus() == OrderItemStatus.REFUNDED
            ) continue;

            validateItemStatusTransition(item.getStatus(), request.getStatus());
        }

        // ── 4. Update all merchant's items to the new status ─────────────────
        for (OrderItem item : merchantItems) {
            if(item.getStatus() == OrderItemStatus.CANCELLED
                    || item.getStatus() == OrderItemStatus.DELETED_PRODUCT
//               || item.getStatus() == OrderItemStatus.REFUNDED
            ) continue;

            item.setStatus(request.getStatus());
            if(item.getStatus() == OrderItemStatus.SHIPPED){
                item.setShippedAt(OffsetDateTime.now());
            }
            if (item.getStatus() == OrderItemStatus.DELIVERED && item.getDeliveredAt() == null) {
                item.setDeliveredAt(OffsetDateTime.now());
            }
            orderItemRepository.save(item);
            if (item.getStatus() == OrderItemStatus.DELIVERED) {
                log.info("Item {} delivered — recording settlement (order={}, merchant={})", item.getId(), item.getOrder().getId(), item.getMerchant().getId());
                settlementService.onItemDelivered(item);
            }
            eventBus.publishOrderStatusChanged(merchantId, item.getId(), item.getStatus(),
                    orderMapper.toMerchantOrderResponse(order, merchantId));
        }

        // ── 5. Load actor for timeline ────────────────────────────────────────
        Merchant actor = merchantRepository.findById(merchantId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Merchant user not found: " + merchantId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                });

        // ── 6. Auto-promote Order.status based on aggregate item states ───────
        OrderStatus oldOrderStatus = order.getStatus();
        OrderStatus newOrderStatus = resolveOrderStatus(order, oldOrderStatus, request.getStatus());

        if (newOrderStatus != oldOrderStatus) {
            log.info("Order {} status auto-promoted {} -> {}", order.getId(), oldOrderStatus, newOrderStatus);
            order.setStatus(newOrderStatus);
            order.setUpdatedAt(OffsetDateTime.now());

            // Add order-level timeline entry for the promotion
            recordTimeline(order, TimelineEventType.ORDER_STATUS_CHANGED, newOrderStatus,
                    ActorRole.MERCHANT, actor.getUser(), actor.getStoreName(),
                    String.format("Order status auto-promoted from %s to %s",
                            oldOrderStatus, newOrderStatus));

            // Doctor-facing "shipped" push notification — fires the first time the order leaves NEW
            notifyIfShipped(order, oldOrderStatus, newOrderStatus);
        }

        // ── 7. Add item-level timeline entry ──────────────────────────────────
        String noteText = request.getNote() != null
                ? request.getNote()
                : String.format("Merchant updated %d item(s) to %s",
                merchantItems.size(), request.getStatus());

        recordTimeline(order, TimelineEventType.ITEM_STATUS_CHANGED, order.getStatus(),
                ActorRole.MERCHANT, actor.getUser(), actor.getStoreName(), noteText);

        Order savedOrder = orderRepository.save(order);
        log.info("Merchant {} updated items in order {} to {}. Order status: {} → {}",
                merchantId, orderId, request.getStatus(), oldOrderStatus, savedOrder.getStatus());

        return orderMapper.toMerchantOrderResponse(savedOrder, merchantId);
    }

    /**
     * Resolves what the Order.status should be after a merchant item status update.
     *
     * Rules:
     *   Merchant → SHIPPED  : if Order was NEW  → promote to PROCESSING
     *   Merchant → DELIVERED: if ALL items across ALL merchants are DELIVERED → promote to DELIVERED
     *   Merchant → CANCELLED: if ALL items across ALL merchants are CANCELLED → promote to CANCELLED
     */
    private OrderStatus resolveOrderStatus(Order order,
                                           OrderStatus currentOrderStatus,
                                           OrderItemStatus newItemStatus) {
        List<OrderItem> allItems = order.getItems();

        switch (newItemStatus) {

            case SHIPPED:
                // Promote NEW → PROCESSING when first merchant ships
                if (currentOrderStatus == OrderStatus.NEW) {
                    return OrderStatus.PROCESSING;
                }

                break;

            case DELIVERED:

                // Promote to DELIVERED only when every item across ALL merchants is DELIVERED
                boolean allDelivered = allItems.stream()
                        .allMatch(item -> item.getStatus() == OrderItemStatus.DELIVERED);
                if (allDelivered) {
                    return OrderStatus.DELIVERED;
                }
                break;

            case CANCELLED:
                // Promote to CANCELLED only when every item across ALL merchants is CANCELLED
                boolean allCancelled = allItems.stream()
                        .allMatch(item -> item.getStatus() == OrderItemStatus.CANCELLED);
                if (allCancelled) {
                    return OrderStatus.CANCELLED;
                }
                break;

            default:
                break;
        }

        return currentOrderStatus; // no change
    }

    // ==================== ADMIN ORDER OPERATIONS ====================

    /**
     * Bulk update orders (admin only)
     */
    @Transactional
    public List<OrderResponse> bulkUpdateOrders(BulkOrderUpdateRequest request, UUID adminId) {
        log.info("Bulk updating {} orders by admin: {}", request.getOrderIds().size(), adminId);

        List<Order> orders = orderRepository.findAllById(request.getOrderIds());

        if (orders.size() != request.getOrderIds().size()) {
            log.warn("Bulk update rejected — some orders not found: admin={} requested={} found={}",
                    adminId, request.getOrderIds().size(), orders.size());
            throw new DocStoreException(
                    HttpStatus.NOT_FOUND,
                    ApiErrorCodes.ORDER_NOT_FOUND,
                    "Some orders not found"
            );
        }

        List<Order> updatedOrders = new ArrayList<>();
        for (Order order : orders) {
            // Validate status transition
            validateStatusTransition(order.getStatus(), request.getStatus());

            OrderStatus oldStatus = order.getStatus();
            order.setStatus(request.getStatus());
            order.setUpdatedAt(OffsetDateTime.now());

            log.info("Bulk update: order={} {} -> {} admin={}", order.getId(), oldStatus, request.getStatus(), adminId);

            // Add timeline entry for each order
            User admin = userRepository.findById(adminId)
                    .orElseThrow(() -> {
                        String notFoundMsg = "Admin not found";
                        log.warn("Lookup failed [{}]: {}", ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                        return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND, notFoundMsg);
                    });

            recordTimeline(order, TimelineEventType.ORDER_STATUS_CHANGED, request.getStatus(),
                    ActorRole.ADMIN, admin, userLabel(admin),
                    request.getNote() != null ? request.getNote() :
                            String.format("Bulk status update from %s to %s", oldStatus, request.getStatus()));

            // Handle status-specific business logic
            handleStatusChange(order);

            // Doctor-facing "shipped" push notification — fires the first time the order leaves NEW
            notifyIfShipped(order, oldStatus, request.getStatus());

            updatedOrders.add(order);
        }

        List<Order> savedOrders = orderRepository.saveAll(updatedOrders);
        log.info("Bulk updated {} orders", savedOrders.size());

        return savedOrders.stream()
                .map(orderMapper::toOrderResponse)
                .collect(Collectors.toList());
    }

    /**
     * Get all orders (admin only) with filters
     */
    @Transactional(readOnly = true)
    public Page<OrderResponse> getAllOrders(OrderFilterRequest filter, int page, int size) {
        log.info("Admin fetching all orders with filters");

        Pageable pageable = PageRequest.of(page, size,
                Sort.by(filter.getSortBy() != null ? filter.getSortBy() : "createdAt")
                        .descending());

        // One term, matched against the order code, the idempotency key and the customer
        // name (see findAdminOrderIdsWithFilters) — no need to guess which the admin meant.
        String rawSearch = (filter.getSearchTerm() != null && !filter.getSearchTerm().isBlank())
                ? filter.getSearchTerm().trim()
                : null;

        Page<Object[]> idsRaw = orderRepository.findAdminOrderIdsWithFilters(
                filter.getOrderId(),
                filter.getCustomerId(),
                filter.getMerchantId(),
                (filter.getStatuses() != null && !filter.getStatuses().isEmpty()) ? filter.getStatuses() : null,
                filter.getStartDate(),
                filter.getEndDate(),
                rawSearch,
                pageable
        );

        List<UUID> orderIds = idsRaw.getContent().stream()
                .map(row -> (UUID) row[0])
                .toList();

        if (orderIds.isEmpty()) {
            log.debug("No orders matched the filters (page={}, size={})", page, size);
            return Page.empty(pageable);
        }

        List<Order> fullOrders = orderRepository.findAllWithDetailsByIds(orderIds);

        Map<UUID, Order> byId = fullOrders.stream()
                .collect(Collectors.toMap(Order::getId, Function.identity()));
        List<Order> ordered = orderIds.stream()
                .map(byId::get)
                .toList();

        Page<Order> orders = new PageImpl<>(ordered, pageable, idsRaw.getTotalElements());

        return orders.map(orderMapper::toOrderResponse);
    }
    /**
     * Get orders requiring attention (for admin dashboard)
     */
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersRequiringAttention() {
        List<OrderStatus> attentionStatuses = Arrays.asList(
                OrderStatus.PAYMENT_FAILED,
                OrderStatus.CANCELLED
        );

        List<Order> orders = orderRepository.findByStatuses(attentionStatuses);

        // Also get orders older than 7 days in CONFIRMED state
        OffsetDateTime sevenDaysAgo = OffsetDateTime.now().minusDays(7);
        List<Order> staleOrders = orderRepository.findByStatusAndCreatedAtBefore(
                OrderStatus.NEW, sevenDaysAgo);

        List<Order> allAttentionOrders = new ArrayList<>();
        allAttentionOrders.addAll(orders);
        allAttentionOrders.addAll(staleOrders);

        log.debug("Orders requiring attention: failedOrCancelled={} staleNew={}", orders.size(), staleOrders.size());
        return allAttentionOrders.stream()
                .distinct()
                .map(orderMapper::toOrderResponse)
                .collect(Collectors.toList());
    }

    /**
     * Get system-wide order statistics for admin dashboard
     */
    @Transactional(readOnly = true)
    public SystemOrderStats getSystemOrderStats() {
        log.info("Getting system-wide order statistics");

        long totalOrders = orderRepository.count();

        // Get count by status
        Map<OrderStatus, Long> statusCounts = new HashMap<>();
        for (OrderStatus status : OrderStatus.values()) {
            long count = orderRepository.countByStatus(status);
            statusCounts.put(status, count);
        }

        // Calculate total revenue
        BigDecimal totalRevenue = orderRepository.findAll().stream()
                .map(Order::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Get revenue from last 30 days
        OffsetDateTime thirtyDaysAgo = OffsetDateTime.now().minusDays(30);
        Page<Order> recentOrders = orderRepository.findByCreatedAtBetween(thirtyDaysAgo, OffsetDateTime.now(), Pageable.unpaged());
        BigDecimal revenueLast30Days = recentOrders.stream()
                .map(Order::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Get orders requiring attention
        List<OrderStatus> attentionStatuses = Arrays.asList(
                OrderStatus.PAYMENT_FAILED,
                OrderStatus.CANCELLED
        );
        long ordersRequiringAttention = orderRepository.countByStatusIn(attentionStatuses);

        // Get orders per merchant
        Map<UUID, Long> ordersPerMerchant = new HashMap<>();
        List<Order> allOrders = orderRepository.findAll();
        for (Order order : allOrders) {
            for (OrderItem item : order.getItems()) {
                UUID merchantId = item.getMerchant().getId();
                ordersPerMerchant.merge(merchantId, 1L, Long::sum);
            }
        }

        // Get orders by date (last 7 days)
        Map<String, Long> ordersByDate = new LinkedHashMap<>();
        for (int i = 6; i >= 0; i--) {
            OffsetDateTime date = OffsetDateTime.now().minusDays(i);
            String dateKey = date.toLocalDate().toString();
            long count = orderRepository.countByCreatedAtBetween(
                    date.withHour(0).withMinute(0).withSecond(0).withNano(0),
                    date.withHour(23).withMinute(59).withSecond(59).withNano(999999999)
            );
            ordersByDate.put(dateKey, count);
        }

        log.debug("System stats: totalOrders={} totalRevenue={} revenueLast30Days={} needingAttention={}",
                totalOrders, totalRevenue, revenueLast30Days, ordersRequiringAttention);
        return SystemOrderStats.builder()
                .totalOrders(totalOrders)
                .statusCounts(statusCounts)
                .totalRevenue(totalRevenue)
                .revenueLast30Days(revenueLast30Days)
                .ordersRequiringAttention(ordersRequiringAttention)
                .ordersPerMerchant(ordersPerMerchant)
                .ordersByDate(ordersByDate)
                .build();
    }

    /** Empty/blank lists are treated the same as "no filter" — normalize to null for the repo layer. */
    private static List<UUID> normalizeMerchantIds(List<UUID> merchantIds) {
        return (merchantIds != null && !merchantIds.isEmpty()) ? merchantIds : null;
    }

    /** Shared validation for the optional statistics date-range filters below. */
    private static void validateOptionalDateRange(OffsetDateTime startDate, OffsetDateTime endDate) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            log.warn("Statistics filter rejected — startDate after endDate: start={} end={}", startDate, endDate);
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.INVALID_FILTER_PARAMS,
                    "startDate must not be after endDate");
        }
    }

    /**
     * Total revenue per merchant across every non-cancelled order item in the system, sorted
     * highest to lowest — powers the "sales amount per merchant" ranking widget shared by the
     * sales-manager dashboard and the admin statistics screen. merchantIds/startDate/endDate are
     * all optional (null/empty → no filter); when nothing is passed this returns exactly what it
     * always did.
     */
    @Transactional(readOnly = true)
    public MerchantRevenueResponse getMerchantRevenueRanking(List<UUID> merchantIds,
                                                             OffsetDateTime startDate,
                                                             OffsetDateTime endDate) {
        validateOptionalDateRange(startDate, endDate);
        log.debug("Merchant revenue ranking: merchants={} start={} end={}", merchantIds == null ? 0 : merchantIds.size(), startDate, endDate);
        List<Object[]> rows = orderItemRepository.sumRevenueByMerchant(
                normalizeMerchantIds(merchantIds), startDate, endDate);

        List<MerchantRevenueEntry> entries = rows.stream()
                .map(row -> MerchantRevenueEntry.builder()
                        .merchantId((UUID) row[0])
                        .merchantName((String) row[1])
                        .revenue((BigDecimal) row[2])
                        .build())
                .collect(Collectors.toList());

        return MerchantRevenueResponse.builder().merchants(entries).build();
    }

    /**
     * CARD vs INSTALLMENT revenue ratio for every merchant (same per-merchant computation as
     * {@link #getMerchantPaymentSplit(UUID)}, just for all merchants at once) — powers the
     * per-merchant payment-split widget on the admin statistics screen. merchantIds/startDate/
     * endDate are optional (null/empty → no filter).
     */
    @Transactional(readOnly = true)
    public MerchantPaymentSplitResponse getMerchantPaymentSplitRanking(List<UUID> merchantIds,
                                                                       OffsetDateTime startDate,
                                                                       OffsetDateTime endDate) {
        validateOptionalDateRange(startDate, endDate);
        log.debug("Merchant payment-split ranking: merchants={} start={} end={}", merchantIds == null ? 0 : merchantIds.size(), startDate, endDate);
        List<Object[]> rows = orderItemRepository.sumRevenueByMerchantAndPaymentType(
                normalizeMerchantIds(merchantIds), startDate, endDate);

        Map<UUID, String> names = new LinkedHashMap<>();
        Map<UUID, BigDecimal> cardTotals = new HashMap<>();
        Map<UUID, BigDecimal> installmentTotals = new HashMap<>();

        for (Object[] row : rows) {
            UUID merchantId = (UUID) row[0];
            String merchantName = (String) row[1];
            PaymentType paymentType = (PaymentType) row[2];
            BigDecimal amount = (BigDecimal) row[3];

            names.putIfAbsent(merchantId, merchantName);
            if (paymentType == PaymentType.INSTALLMENT) {
                installmentTotals.merge(merchantId, amount, BigDecimal::add);
            } else {
                cardTotals.merge(merchantId, amount, BigDecimal::add);
            }
        }

        List<MerchantPaymentSplitEntry> entries = new ArrayList<>();
        for (Map.Entry<UUID, String> e : names.entrySet()) {
            BigDecimal card = cardTotals.getOrDefault(e.getKey(), BigDecimal.ZERO);
            BigDecimal installment = installmentTotals.getOrDefault(e.getKey(), BigDecimal.ZERO);
            BigDecimal total = card.add(installment);

            double cardRatio = total.compareTo(BigDecimal.ZERO) == 0
                    ? 0.0
                    : card.divide(total, 6, RoundingMode.HALF_UP).doubleValue();
            double installmentRatio = total.compareTo(BigDecimal.ZERO) == 0
                    ? 0.0
                    : installment.divide(total, 6, RoundingMode.HALF_UP).doubleValue();

            entries.add(MerchantPaymentSplitEntry.builder()
                    .merchantId(e.getKey())
                    .merchantName(e.getValue())
                    .cardRatio(cardRatio)
                    .installmentRatio(installmentRatio)
                    .build());
        }

        entries.sort(Comparator.comparing(MerchantPaymentSplitEntry::getMerchantName));

        return MerchantPaymentSplitResponse.builder().merchants(entries).build();
    }

    /**
     * Order status breakdown (counts, not percentages) per merchant — how many of each
     * merchant's orders are NEW/PROCESSING/DELIVERED/CANCELLED. Powers the per-merchant status
     * breakdown widget on the admin statistics screen. Sorted by total order count, highest first.
     * merchantIds/startDate/endDate are optional (null/empty → no filter).
     */
    @Transactional(readOnly = true)
    public MerchantStatusBreakdownResponse getMerchantStatusBreakdown(List<UUID> merchantIds,
                                                                      OffsetDateTime startDate,
                                                                      OffsetDateTime endDate) {
        validateOptionalDateRange(startDate, endDate);
        log.debug("Merchant status breakdown: merchants={} start={} end={}", merchantIds == null ? 0 : merchantIds.size(), startDate, endDate);
        List<Object[]> rows = orderRepository.countOrdersByMerchantAndStatus(
                normalizeMerchantIds(merchantIds), startDate, endDate);

        Map<UUID, String> names = new LinkedHashMap<>();
        Map<UUID, Map<OrderStatus, Long>> counts = new HashMap<>();

        for (Object[] row : rows) {
            UUID merchantId = (UUID) row[0];
            String merchantName = (String) row[1];
            OrderStatus status = (OrderStatus) row[2];
            Long count = (Long) row[3];

            names.putIfAbsent(merchantId, merchantName);
            counts.computeIfAbsent(merchantId, k -> new EnumMap<>(OrderStatus.class)).put(status, count);
        }

        List<MerchantStatusBreakdownEntry> entries = new ArrayList<>();
        for (Map.Entry<UUID, String> e : names.entrySet()) {
            Map<OrderStatus, Long> statusCounts = counts.getOrDefault(e.getKey(), Collections.emptyMap());
            entries.add(MerchantStatusBreakdownEntry.builder()
                    .merchantId(e.getKey())
                    .merchantName(e.getValue())
                    .newCount(statusCounts.getOrDefault(OrderStatus.NEW, 0L))
                    .processingCount(statusCounts.getOrDefault(OrderStatus.PROCESSING, 0L))
                    .deliveredCount(statusCounts.getOrDefault(OrderStatus.DELIVERED, 0L))
                    .cancelledCount(statusCounts.getOrDefault(OrderStatus.CANCELLED, 0L))
                    .build());
        }

        entries.sort((a, b) -> Long.compare(
                b.getNewCount() + b.getProcessingCount() + b.getDeliveredCount() + b.getCancelledCount(),
                a.getNewCount() + a.getProcessingCount() + a.getDeliveredCount() + a.getCancelledCount()));

        return MerchantStatusBreakdownResponse.builder().merchants(entries).build();
    }

    /**
     * Total order count per merchant (excluding cancelled items, same convention as
     * {@link #getMerchantRevenueRanking}), sorted highest to lowest — the count-based
     * counterpart to the revenue ranking, for the admin statistics screen. merchantIds/startDate/
     * endDate are optional (null/empty → no filter).
     */
    @Transactional(readOnly = true)
    public MerchantOrderCountResponse getMerchantOrderCountRanking(List<UUID> merchantIds,
                                                                   OffsetDateTime startDate,
                                                                   OffsetDateTime endDate) {
        validateOptionalDateRange(startDate, endDate);
        log.debug("Merchant order-count ranking: merchants={} start={} end={}", merchantIds == null ? 0 : merchantIds.size(), startDate, endDate);
        List<Object[]> rows = orderRepository.countOrdersByMerchantRanking(
                normalizeMerchantIds(merchantIds), startDate, endDate);

        List<MerchantOrderCountEntry> entries = rows.stream()
                .map(row -> MerchantOrderCountEntry.builder()
                        .merchantId((UUID) row[0])
                        .merchantName((String) row[1])
                        .orderCount((Long) row[2])
                        .build())
                .collect(Collectors.toList());

        return MerchantOrderCountResponse.builder().merchants(entries).build();
    }

    // ==================== PRIVATE HELPER METHODS ====================

    /**
     * Single choke-point for appending to an order's timeline.
     *
     * <p>Persists the (immutable) entry, keeps the in-memory {@code order.timeline} collection in
     * sync, and pushes the mapped entry to any live SSE subscribers for this order. Every timeline
     * write in this service goes through here so the semantic fields ({@code eventType},
     * {@code actorRole}, {@code actorLabel}) and the live-stream push can never drift apart.
     */
    private void recordTimeline(Order order,
                                TimelineEventType eventType,
                                OrderStatus status,
                                ActorRole actorRole,
                                User actor,
                                String actorLabel,
                                String note) {
        OrderTimeline entry = OrderTimeline.builder()
                .order(order)
                .eventType(eventType)
                .status(status)
                .actorRole(actorRole)
                .actor(actor)
                .actorLabel(actorLabel)
                .note(note)
                .build();

        orderTimelineRepository.save(entry); // @CreationTimestamp populates occurredAt on flush
        log.debug("Timeline recorded: order={} event={} status={} actorRole={}",
                order.getId(), eventType, status, actorRole);
        if (order.getTimeline() != null) {
            order.getTimeline().add(entry);
        }

        OrderResponse.TimelineEntry dto = orderMapper.toTimelineEntry(entry);

        // (a) Order-detail page: anyone watching this single order's live timeline.
        timelineStream.publish(order.getId(), dto);

        // (b) Merchant/admin dashboards: the same entry on the merchant-scoped + global feed. Scope is
        //     every merchant that has items in this order; the bus also delivers to global subscribers.
        Set<UUID> participatingMerchants = order.getItems() == null
                ? Collections.emptySet()
                : order.getItems().stream()
                .filter(i -> i.getMerchant() != null && i.getMerchant().getId() != null)
                .map(i -> i.getMerchant().getId())
                .collect(Collectors.toSet());
        eventBus.publishTimelineAppended(participatingMerchants, dto);
    }

    /** Masks all but the last 3 characters — phone numbers are PII and must not appear in logs. */
    private static String maskPhone(String phone) {
        if (phone == null || phone.length() <= 3) return "***";
        return "***" + phone.substring(phone.length() - 3);
    }

    /** Display label for a human actor: full name when available, else phone/email. */
    private String userLabel(User user) {
        if (user == null) return null;
        if (user.getProfile() != null && user.getProfile().getFullName() != null) {
            return user.getProfile().getFullName();
        }
        return user.getPhone() != null ? user.getPhone() : user.getEmail();
    }

    /**
     * Validate status transitions
     */
    private void validateStatusTransition(OrderStatus currentStatus, OrderStatus newStatus) {
        // Define valid transitions
        Map<OrderStatus, List<OrderStatus>> validTransitions = new HashMap<>();
        validTransitions.put(OrderStatus.NEW,
                Arrays.asList(OrderStatus.PROCESSING, OrderStatus.CANCELLED, OrderStatus.PAYMENT_FAILED));
        validTransitions.put(OrderStatus.PROCESSING,
                Arrays.asList(OrderStatus.DELIVERED, OrderStatus.CANCELLED));
        validTransitions.put(OrderStatus.DELIVERED,
                Arrays.asList(OrderStatus.REFUNDED));
        validTransitions.put(OrderStatus.PAYMENT_FAILED,
                Arrays.asList(OrderStatus.CANCELLED));
        validTransitions.put(OrderStatus.CANCELLED,
                Collections.emptyList());
        validTransitions.put(OrderStatus.REFUNDED,
                Collections.emptyList());

        List<OrderStatus> allowed = validTransitions.getOrDefault(currentStatus, Collections.emptyList());
        if (!allowed.contains(newStatus)) {
            log.warn("Invalid order status transition rejected: {} -> {}", currentStatus, newStatus);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.INVALID_STATUS_TRANSITION,
                    String.format("Cannot transition from %s to %s", currentStatus, newStatus)
            );
        }
    }

    /**
     * Handle business logic for status changes
     */
    /**
     * Sends the doctor-facing "your order has shipped" push the first time an order leaves
     * NEW — i.e. the first merchant shipment, wherever it's triggered from (merchant bulk
     * item update, a manual admin/merchant status change, or an admin bulk update).
     */
    private void notifyIfShipped(Order order, OrderStatus oldStatus, OrderStatus newStatus) {
        if (oldStatus == OrderStatus.NEW && newStatus == OrderStatus.PROCESSING) {
            log.info("Sending 'order shipped' push: order={} doctor={}", order.getId(),
                    order.getUser() != null ? order.getUser().getId() : null);
            pushNotificationService.sendOrderShipped(order.getUser(), order);
        }
    }

    private void handleStatusChange(Order order) {
        log.debug("Applying status side-effects: order={} status={} items={}",
                order.getId(), order.getStatus(), order.getItems().size());
        if (order.getStatus() == OrderStatus.CANCELLED) {
            // Restore stock for cancelled orders
            for (OrderItem item : order.getItems()) {
                ProductUnit productUnit = item.getProductUnit();
                productUnit.setQuantityInStock(productUnit.getQuantityInStock() + item.getQty());
                productUnitRepository.save(productUnit);
                eventBus.publishStockChanged(productUnit);

                // Update item status
                item.setStatus(OrderItemStatus.CANCELLED);
                orderItemRepository.save(item);
                eventBus.publishOrderStatusChanged(item.getMerchant().getId(), item.getId(), OrderItemStatus.CANCELLED,
                        orderMapper.toMerchantOrderResponse(order, item.getMerchant().getId()));
            }
        }
//        else if (order.getStatus() == OrderStatus.REFUNDED) {
//            // Process refund logic
//            // Restore stock if needed
//            for (OrderItem item : order.getItems()) {
//                ProductUnit productUnit = item.getProductUnit();
//                productUnit.setQuantityInStock(productUnit.getQuantityInStock() + item.getQty());
//                productUnitRepository.save(productUnit);
//
//                // Update item status
//                item.setStatus(OrderItemStatus.REFUNDED);
//                orderItemRepository.save(item);
//            }
//        }
        else if (order.getStatus() == OrderStatus.PROCESSING) {
            // Update item statuses
            for (OrderItem item : order.getItems()) {
                item.setStatus(OrderItemStatus.SHIPPED);
                orderItemRepository.save(item);
                eventBus.publishOrderStatusChanged(item.getMerchant().getId(), item.getId(), OrderItemStatus.SHIPPED,
                        orderMapper.toMerchantOrderResponse(order, item.getMerchant().getId()));
            }
        } else if (order.getStatus() == OrderStatus.DELIVERED) {
            // Update item statuses
            for (OrderItem item : order.getItems()) {
                item.setStatus(OrderItemStatus.DELIVERED);
                if (item.getDeliveredAt() == null) {
                    item.setDeliveredAt(OffsetDateTime.now());
                }
                orderItemRepository.save(item);
                log.info("Item {} delivered — recording settlement (order={}, merchant={})", item.getId(), item.getOrder().getId(), item.getMerchant().getId());
                settlementService.onItemDelivered(item);
                eventBus.publishOrderStatusChanged(item.getMerchant().getId(), item.getId(), OrderItemStatus.DELIVERED,
                        orderMapper.toMerchantOrderResponse(order, item.getMerchant().getId()));
            }
        }
    }

    /**
     * Update individual order item status
     */
    private void updateOrderItemStatus(Order order, OrderUpdateRequest.ItemStatusUpdate itemUpdate,
                                       UUID actorId, ActorRole actorRole) {
        OrderItem item = orderItemRepository.findById(itemUpdate.getOrderItemId())
                .orElseThrow(() -> {
                    log.warn("Order item not found: order={} item={}", order.getId(), itemUpdate.getOrderItemId());
                    return new DocStoreException(
                            HttpStatus.NOT_FOUND,
                            ApiErrorCodes.ORDER_ITEM_NOT_FOUND,
                            "Order item not found"
                    );
                });

        if (!item.getOrder().getId().equals(order.getId())) {
            log.warn("Item update rejected — item belongs to a different order: order={} item={}", order.getId(), item.getId());
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.INVALID_REQUEST,
                    "Item does not belong to this order"
            );
        }

        // Validate item status transition
        validateItemStatusTransition(item.getStatus(), itemUpdate.getStatus());

        item.setStatus(itemUpdate.getStatus());
        if (itemUpdate.getStatus() == OrderItemStatus.DELIVERED && item.getDeliveredAt() == null) {
            item.setDeliveredAt(OffsetDateTime.now());
        }
        orderItemRepository.save(item);
        if (itemUpdate.getStatus() == OrderItemStatus.DELIVERED) {
            log.info("Item {} delivered — recording settlement (order={}, merchant={})", item.getId(), item.getOrder().getId(), item.getMerchant().getId());
            settlementService.onItemDelivered(item);
        }
        eventBus.publishOrderStatusChanged(item.getMerchant().getId(), item.getId(), item.getStatus(),
                orderMapper.toMerchantOrderResponse(order, item.getMerchant().getId()));

        // Add timeline entry for item status change
        User actor = userRepository.findById(actorId).orElse(null);
        if (actor == null) {
            log.warn("Actor not found while recording item status change: order={} actor={}", order.getId(), actorId);
        }
        recordTimeline(order, TimelineEventType.ITEM_STATUS_CHANGED, order.getStatus(),
                actorRole, actor, userLabel(actor),
                String.format("Item %s status updated to %s: %s",
                        item.getProduct().getNameEn(),
                        itemUpdate.getStatus(),
                        itemUpdate.getNote() != null ? itemUpdate.getNote() : ""));
    }

    /**
     * Validate item status transitions
     */
    private void validateItemStatusTransition(OrderItemStatus currentStatus, OrderItemStatus newStatus) {
        Map<OrderItemStatus, List<OrderItemStatus>> validTransitions = new HashMap<>();
        validTransitions.put(OrderItemStatus.NEW,
                Arrays.asList(OrderItemStatus.SHIPPED, OrderItemStatus.CANCELLED));
        validTransitions.put(OrderItemStatus.SHIPPED,
                Arrays.asList(OrderItemStatus.DELIVERED, OrderItemStatus.CANCELLED));
//        validTransitions.put(OrderItemStatus.DELIVERED,
//                Arrays.asList(OrderItemStatus.REFUNDED));
//        validTransitions.put(OrderItemStatus.CANCELLED,
//                Collections.emptyList());
//        validTransitions.put(OrderItemStatus.PAYMENT_FAILED,
//                Arrays.asList(OrderItemStatus.CANCELLED));
//        validTransitions.put(OrderItemStatus.REFUNDED,
//                Collections.emptyList());

        List<OrderItemStatus> allowed = validTransitions.getOrDefault(currentStatus, Collections.emptyList());
        if (!allowed.contains(newStatus)) {
            log.warn("Invalid order item status transition rejected: {} -> {}", currentStatus, newStatus);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.INVALID_STATUS_TRANSITION,
                    String.format("Cannot transition item from %s to %s", currentStatus, newStatus)
            );
        }
    }

    // ==================== CAPTAIN ASSIGNMENT OPERATIONS ====================

    /**
     * Assign a captain to all non-cancelled order items of a specific order for a merchant
     */
    @Transactional
    public String assignCaptainToOrder(UUID merchantId, UUID orderId, String captainPhone) {
        log.info("Assigning captain {} to order {} for merchant {}", maskPhone(captainPhone), orderId, merchantId);

        // 1. Verify merchant exists
        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Merchant not found: " + merchantId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.MERCHANT_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.MERCHANT_NOT_FOUND, notFoundMsg);
                });

        // 2. Verify captain exists
        Captain captain = captainRepository.findByPhone(captainPhone)
                .orElseThrow(() -> {
                    log.warn("Assign captain rejected — captain not found: phone={} order={} merchant={}",
                            maskPhone(captainPhone), orderId, merchantId);
                    return new DocStoreException(
                            HttpStatus.NOT_FOUND,
                            ApiErrorCodes.NOT_FOUND,
                            "Captain not found: " + captainPhone
                    );
                });

        // 3. Verify captain is assigned to this merchant (unidirectional check)
        boolean isCaptainAssignedToMerchant = merchant.hasCaptain(captain.getPhone());
        if (!isCaptainAssignedToMerchant) {
            log.warn("Assign captain rejected — captain not linked to merchant: captain={} merchant={}",
                    maskPhone(captainPhone), merchantId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.CAPTAIN_NOT_ASSIGNED_TO_MERCHANT,
                    "Captain is not assigned to this merchant"
            );
        }

        // 4. Verify order exists
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Order not found: " + orderId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                });

        // 5. Get all non-cancelled order items for this merchant in this order
        List<OrderItem> orderItems = order.getItems().stream()
                .filter(item -> item.getMerchant().getId().equals(merchantId))
                .filter(item -> item.getStatus() != OrderItemStatus.CANCELLED)
                .collect(Collectors.toList());

        if (orderItems.isEmpty()) {
            log.warn("Captain operation rejected — no active items for merchant {} in order {}", merchantId, orderId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.ORDER_ITEM_NOT_FOUND,
                    "No active items found in this order for the merchant"
            );
        }

        // 6. Check if any items already have a captain assigned (optional validation)
        boolean hasExistingCaptain = orderItems.stream()
                .anyMatch(item -> item.getCaptain() != null);
        if (hasExistingCaptain) {
            // You can either throw an error or allow reassignment
            // For now, we'll allow reassignment with a warning
            log.warn("Some items in order {} already have a captain assigned. Reassigning to captain {}",
                    orderId, maskPhone(captainPhone));
        }

        // 7. Assign captain to all order items
        String qrToken = UUID.randomUUID().toString(); // ONE token shared across this merchant's items

        for (OrderItem item : orderItems) {
            item.setCaptain(captain);
            item.setQrToken(qrToken);
        }

        orderItemRepository.saveAll(orderItems);

        // Build the encoded payload to hand back to the client for QR rendering
        String qrPayload = QrPayloadCodec.encode(orderId, merchantId, qrToken);

        orderItemRepository.saveAll(orderItems);

        // 8. Add timeline entry
        recordTimeline(order, TimelineEventType.CAPTAIN_ASSIGNED, order.getStatus(),
                ActorRole.MERCHANT, merchant.getUser(), merchant.getStoreName(),
                String.format("Captain %s (%s) assigned to %d item(s) by merchant %s",
                        captain.getName(), captain.getPhone(), orderItems.size(), merchant.getStoreName()));

        // Never log qrToken / qrPayload — the token is the one-time delivery secret.
        log.info("Captain {} assigned to {} items in order {}", maskPhone(captainPhone), orderItems.size(), orderId);
        return qrPayload;
    }

    /**
     * Remove captain assignment from all order items of a specific order for a merchant
     */
    @Transactional
    public void removeCaptainFromOrder(UUID merchantId, UUID orderId) {
        log.info("Removing captain from order {} for merchant {}", orderId, merchantId);

        // 1. Verify merchant exists
        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Merchant not found: " + merchantId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.MERCHANT_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.MERCHANT_NOT_FOUND, notFoundMsg);
                });

        // 2. Verify order exists
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Order not found: " + orderId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                });

        // 3. Get all non-cancelled order items for this merchant in this order
        List<OrderItem> orderItems = order.getItems().stream()
                .filter(item -> item.getMerchant().getId().equals(merchantId))
                .filter(item -> item.getStatus() != OrderItemStatus.CANCELLED)
                .collect(Collectors.toList());

        if (orderItems.isEmpty()) {
            log.warn("Captain operation rejected — no active items for merchant {} in order {}", merchantId, orderId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.ORDER_ITEM_NOT_FOUND,
                    "No active items found in this order for the merchant"
            );
        }

        // 4. Check if any items have a captain assigned
        boolean hasCaptainAssigned = orderItems.stream()
                .anyMatch(item -> item.getCaptain() != null);
        if (!hasCaptainAssigned) {
            log.warn("Remove captain rejected — no captain assigned: order={} merchant={}", orderId, merchantId);
            throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.NO_CAPTAIN_ASSIGNED,
                    "No captain is assigned to any items in this order"
            );
        }

        // 5. Remove captain from all order items
        for (OrderItem item : orderItems) {
            item.setCaptain(null);
        }

        orderItemRepository.saveAll(orderItems);

        // 6. Add timeline entry
        recordTimeline(order, TimelineEventType.CAPTAIN_REMOVED, order.getStatus(),
                ActorRole.MERCHANT, merchant.getUser(), merchant.getStoreName(),
                String.format("Captain removed from %d item(s) by merchant %s",
                        orderItems.size(), merchant.getStoreName()));

        log.info("Captain removed from {} items in order {}", orderItems.size(), orderId);
    }

//    /**
//     * Get the assigned captain for a specific order and merchant
//     */
//    @Transactional(readOnly = true)
//    public CaptainDTO getAssignedCaptainForOrder(UUID merchantId, UUID orderId) {
//        log.info("Getting assigned captain for order {} and merchant {}", orderId, merchantId);
//
//        // 1. Verify merchant exists
//        merchantRepository.findById(merchantId)
//                .orElseThrow(() -> new DocStoreException(
//                        HttpStatus.NOT_FOUND,
//                        ApiErrorCodes.MERCHANT_NOT_FOUND,
//                        "Merchant not found: " + merchantId
//                ));
//
//        // 2. Verify order exists
//        Order order = orderRepository.findById(orderId)
//                .orElseThrow(() -> new DocStoreException(
//                        HttpStatus.NOT_FOUND,
//                        ApiErrorCodes.ORDER_NOT_FOUND,
//                        "Order not found: " + orderId
//                ));
//
//        // 3. Get the first order item with a captain assigned for this merchant
//        OrderItem itemWithCaptain = order.getItems().stream()
//                .filter(item -> item.getMerchant().getId().equals(merchantId))
//                .filter(item -> item.getStatus() != OrderItemStatus.CANCELLED)
//                .filter(item -> item.getCaptainPhone() != null)
//                .findFirst()
//                .orElseThrow(() -> new DocStoreException(
//                        HttpStatus.NOT_FOUND,
//                        ApiErrorCodes.NO_CAPTAIN_ASSIGNED,
//                        "No captain assigned to any items in this order"
//                ));
//
//        Optional<Captain> captain = Optional.ofNullable(captainRepository.findByPhone(itemWithCaptain.getCaptainPhone())
//                .orElseThrow(() -> new DocStoreException(
//                        HttpStatus.NOT_FOUND,
//                        ApiErrorCodes.NOT_FOUND,
//                        "Captain not found"
//                )));
//
//        if(captain.isPresent()) {
//            return CaptainDTO.builder()
//                    .name(captain.get().getName())
//                    .phone(captain.get().getPhone())
//                    .build();
//        }
//        return null;
//    }


    @Transactional
    public OrderResponse confirmMerchantDelivery(String qrPayload, UUID doctorUserId) {

        QrPayloadCodec.DecodedQr decoded;
        try {
            decoded = QrPayloadCodec.decode(qrPayload);
        } catch (RuntimeException e) {
            // Never log the payload itself — it carries the one-time delivery token.
            log.warn("Delivery confirmation rejected — undecodable QR payload: doctor={} cause={}",
                    doctorUserId, e.getClass().getSimpleName());
            throw e;
        }
        UUID orderId = decoded.orderId();
        UUID merchantId = decoded.merchantId();
        String scannedToken = decoded.token();
        log.info("Delivery confirmation requested: doctor={} order={} merchant={}", doctorUserId, orderId, merchantId);

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Order not found: " + orderId;
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.ORDER_NOT_FOUND, notFoundMsg);
                });

        // 1. Ownership
        if (!order.getUser().getId().equals(doctorUserId)) {
            log.warn("Delivery confirmation rejected (not the order owner): order={} caller={}", orderId, doctorUserId);
            throw new DocStoreException(HttpStatus.FORBIDDEN,
                    ApiErrorCodes.FORBIDDEN, "This order does not belong to you");
        }

        // 2. Get this merchant's items only
        List<OrderItem> merchantItems = order.getItems().stream()
                .filter(item -> item.getMerchant().getId().equals(merchantId))
                .filter(item -> item.getStatus() != OrderItemStatus.CANCELLED)
                .collect(Collectors.toList());

        if (merchantItems.isEmpty()) {
            log.warn("Rejected — merchant has no active items in order: order={} merchant={}", orderId, merchantId);
            throw new DocStoreException(HttpStatus.NOT_FOUND,
                    ApiErrorCodes.ORDER_NOT_FOUND, "No items for this merchant in this order");
        }

        // 3. Every item must currently be SHIPPED and carry the matching token
        for (OrderItem item : merchantItems) {
            if (item.getStatus() != OrderItemStatus.SHIPPED) {
                log.warn("Delivery confirmation rejected (item {} is {}, not SHIPPED): order={} merchant={}",
                        item.getId(), item.getStatus(), orderId, merchantId);
                throw new DocStoreException(HttpStatus.CONFLICT,
                        ApiErrorCodes.INVALID_STATE, "Not all items are awaiting delivery confirmation");
            }
            if (item.getQrToken() == null || !item.getQrToken().equals(scannedToken)) {
                log.warn("Delivery confirmation rejected (invalid/used QR token): order={} merchant={} item={}",
                        orderId, merchantId, item.getId());
                throw new DocStoreException(HttpStatus.CONFLICT,
                        ApiErrorCodes.INVALID_TOKEN, "Invalid or already-used QR code");
            }
        }

        // 4. Confirm all of them together
        for (OrderItem item : merchantItems) {
            item.setStatus(OrderItemStatus.DELIVERED);
            item.setDeliveredAt(OffsetDateTime.now());
            item.setQrToken(null); // invalidate — one-time use
            orderItemRepository.save(item);
            log.info("Item {} delivered — recording settlement (order={}, merchant={})", item.getId(), item.getOrder().getId(), item.getMerchant().getId());
            settlementService.onItemDelivered(item);
            eventBus.publishOrderStatusChanged(merchantId, item.getId(), OrderItemStatus.DELIVERED,
                    orderMapper.toMerchantOrderResponse(order, merchantId));
        }

        // 5. Timeline: doctor confirmed delivery of this merchant's items
        User confirmingDoctor = order.getUser();
        String merchantStoreName = merchantItems.get(0).getMerchant().getStoreName();
        recordTimeline(order, TimelineEventType.DELIVERY_CONFIRMED, order.getStatus(),
                ActorRole.DOCTOR, confirmingDoctor, userLabel(confirmingDoctor),
                String.format("Doctor confirmed delivery for merchant %s", merchantStoreName));

        // 6. Reuse your existing promotion logic (unchanged)
        OrderStatus oldOrderStatus = order.getStatus();
        OrderStatus newOrderStatus = resolveOrderStatus(order, oldOrderStatus, OrderItemStatus.DELIVERED);
        if (newOrderStatus != oldOrderStatus) {
            log.info("Order {} status auto-promoted {} -> {}", order.getId(), oldOrderStatus, newOrderStatus);
            order.setStatus(newOrderStatus);
            order.setUpdatedAt(OffsetDateTime.now());
            // Add order-level timeline entry for the promotion
            recordTimeline(order, TimelineEventType.ORDER_STATUS_CHANGED, newOrderStatus,
                    ActorRole.DOCTOR, confirmingDoctor, userLabel(confirmingDoctor),
                    String.format("Order status auto-promoted from %s to %s",
                            oldOrderStatus, newOrderStatus));
        }

        Order saved = orderRepository.save(order);
        log.info("Delivery confirmed by doctor {}: order={} merchant={} items={} orderStatus={}",
                doctorUserId, orderId, merchantId, merchantItems.size(), saved.getStatus());
        return orderMapper.toOrderResponse(saved);
    }
}
