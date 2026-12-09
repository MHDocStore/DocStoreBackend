package com.qicard.docstore.modules.orders.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.common.service.ConfigsService;
import com.qicard.docstore.common.utils.Util;
import com.qicard.docstore.modules.catalog.entity.ProductUnit;
import com.qicard.docstore.modules.catalog.enums.ProductStatus;
import com.qicard.docstore.modules.catalog.repository.ProductUnitRepository;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.orders.dto.*;
import com.qicard.docstore.modules.orders.dto.request.AddCartItemRequest;
import com.qicard.docstore.modules.orders.dto.request.CreateCartRequest;
import com.qicard.docstore.modules.orders.dto.request.UpdateCartItemRequest;
import com.qicard.docstore.modules.orders.dto.response.CartItemResponse;
import com.qicard.docstore.modules.orders.dto.response.CartMerchantGroupResponse;
import com.qicard.docstore.modules.orders.dto.response.CartResponse;
import com.qicard.docstore.modules.orders.dto.response.CartValidationResponse;
import com.qicard.docstore.modules.orders.entity.Cart;
import com.qicard.docstore.modules.orders.entity.CartItem;
import com.qicard.docstore.modules.orders.mapper.CartMapper;
import com.qicard.docstore.modules.orders.repository.CartItemRepository;
import com.qicard.docstore.modules.orders.repository.CartRepository;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.repository.UserRepository;
import com.qicard.docstore.modules.wallet.services.SettlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Core service for the doctor's shopping cart.
 *
 * Responsibilities:
 * - One active cart per doctor at any time. A new cart is created on first addItem.
 * - snapshotPrice is locked at add-time (current unit price).
 * - validateCart() detects price drift and stock shortfalls before checkout.
 * - clearCart() is called by OrderService after a successful order is created.
 *
 * Cart TTL (time-to-live): every mutation extends expiresAt by cartTtlHours (default 24h).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CartService {

    private final CartRepository       cartRepository;
    private final CartItemRepository   cartItemRepository;
    private final ProductUnitRepository productUnitRepository;
    private final UserRepository       userRepository;
    private final CartMapper           cartMapper;
    private final ConfigsService       configsService;

    /**
     * How many hours the cart stays alive after the last interaction.
     * Configured in application.properties: docstore.cart.ttl-hours=24
     */
    @Value("${docstore.cart.ttl-hours:24}")
    private int cartTtlHours;

    // ─────────────────────────────────────────────────────────────────────────
    // CREATE CART
    // ─────────────────────────────────────────────────────────────────────────


    /**
     * Syncs the doctor's server-side cart to exactly the items in {@code request} and
     * returns it — the checkout step the app calls right before POST /orders.
     *
     * <p><b>Replace, not append.</b> The doctor's device holds the real cart; this
     * endpoint mirrors it. Any items left in the active cart from an earlier attempt are
     * dropped first. That makes the call idempotent: when order creation fails (price
     * drift, stock, network) and the doctor taps "try again", the retry rebuilds the same
     * cart instead of stacking a second copy of every line on top of the abandoned one —
     * which is what used to make the next checkout look like a cart "already exists" with
     * doubled quantities.
     */
    @Transactional
    public CartResponse createCart(UUID doctorId, @Valid CreateCartRequest request) {
        log.info("Syncing cart: doctor={} incomingItems={}", doctorId, request.cartItems().size());
        Cart cart = getOrCreateCart(doctorId);

        if (!cart.getItems().isEmpty()) {
            log.info("Replacing {} leftover item(s) in cart {} for doctor {}",
                    cart.getItems().size(), cart.getId(), doctorId);
            // orphanRemoval on Cart.items turns this into DELETEs; flush so the rows are
            // gone before the new ones are inserted.
            cart.getItems().clear();
            cartRepository.saveAndFlush(cart);
        }

        request.cartItems().forEach(cartItemRequest -> addItem(doctorId, cartItemRequest));

        CartResponse synced = buildCartResponse(cart);
        log.info("Cart synced: doctor={} cart={} items={} grandTotal={}",
                doctorId, cart.getId(), synced.totalItemCount(), synced.grandTotal());
        return synced;
    }


    // ─────────────────────────────────────────────────────────────────────────
    // ADD ITEM
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Adds a product unit to the doctor's active cart.
     *
     * If the same product unit is already in the cart, the quantity is incremented
     * rather than creating a duplicate line item.
     *
     * Stock is checked at add-time. snapshotPrice is locked at the current unit price.
     *
     * @param doctorId  UUID of the authenticated doctor
     * @param request   contains productUnitId, qty, optional buyerNote
     * @return          the updated full cart
     */
    @Transactional
    public CartResponse addItem(UUID doctorId, AddCartItemRequest request) {
        log.debug("Adding cart item: doctor={} productUnit={} qty={} paymentType={} installmentType={} installmentMonths={}",
                doctorId, request.productUnitId(), request.qty(), request.paymentType(),
                request.installmentType(), request.installmentMonths());

        // 1. Load the product unit and verify it is active (LIVE status)
        ProductUnit unit = productUnitRepository.findById(request.productUnitId())
                .orElseThrow(() -> {
                    log.warn("Add to cart rejected — product unit not found: doctor={} productUnit={}",
                            doctorId, request.productUnitId());
                    return new DocStoreException(
                            HttpStatus.NOT_FOUND,
                            ApiErrorCodes.PRODUCT_NOT_FOUND,
                            "Product unit not found");
                });

        validateProductUnitIsActive(unit);

        // 2. Check stock availability
        if (unit.getQuantityInStock() < request.qty()) {
            log.warn("Insufficient stock: doctor={} productUnit={} requested={} available={}",
                    doctorId, unit.getId(), request.qty(), unit.getQuantityInStock());
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.INSUFFICIENT_STOCK,
                    "Requested qty (" + request.qty() + ") exceeds available stock (" + unit.getQuantityInStock() + ")");
        }

        // 3. Load or create the active cart
        Cart cart =  getOrCreateCart(doctorId);

        BigDecimal unitPrice = resolveUnitPrice(unit);
        PaymentType paymentType = request.paymentType() != null ? request.paymentType() : PaymentType.CARD;
        InstallmentType installmentType = request.installmentType();
        Integer installmentMonths = null;
        BigDecimal installmentPrice = null;

        if (paymentType == PaymentType.INSTALLMENT) {
            // AQSATI only accepts one amount + one countOfMonth per checkout, so at most
            // one installment item is allowed in the cart at a time — two items with
            // different installmentMonths couldn't be combined into a single AQSATI session.
            boolean cartHasInstallmentItem = cart.getItems().stream()
                    .anyMatch(i -> i.getPaymentType() == PaymentType.INSTALLMENT);
            if (cartHasInstallmentItem) {
                log.warn("Add to cart rejected — cart already has an installment item: doctor={} productUnit={}",
                        doctorId, unit.getId());
                throw new DocStoreException(
                        HttpStatus.CONFLICT,
                        ApiErrorCodes.CART_INSTALLMENT_ITEM_LIMIT,
                        "Only one installment item is allowed in the cart at a time. " +
                                "Remove the existing one before adding another."
                );
            }
            if (installmentType == null) {
                log.warn("Add to cart rejected — installmentType missing for INSTALLMENT item: doctor={} productUnit={}",
                        doctorId, unit.getId());
                throw DocStoreException.badRequest("installmentType is required when paymentType is INSTALLMENT");
            }
            if (installmentType == InstallmentType.FINANCED) {
                // Financed Installment — retained for backward compatibility only; no current
                // client flow lets a doctor choose this plan.
                installmentMonths = 10;
                BigDecimal rate = configsService.getBigDecimal(SettlementService.KEY_RATE_INSTALLMENT_10, new BigDecimal("20"));
                installmentPrice = Util.computeInstallmentPricePerUnit(unitPrice, installmentMonths, rate);
                log.debug("FINANCED installment priced: productUnit={} months={} rate={} perUnit={}",
                        unit.getId(), installmentMonths, rate, installmentPrice);
            } else {
                int min = configsService.getInt(SettlementService.KEY_MIN_MONTHS_36, 1);
                int max = configsService.getInt(SettlementService.KEY_MAX_MONTHS_36, 18);
                log.debug("Validating NON_FINANCED installment months: requested={} allowed=[{}, {}]",
                        request.installmentMonths(), min, max);
                Util.validateInstallment36Months(request.installmentMonths(), min, max);
                installmentMonths = request.installmentMonths();
                installmentPrice = resolveInstallmentMonthlyPrice(unit, installmentMonths);
                log.debug("NON_FINANCED installment priced: productUnit={} months={} monthlyPrice={}",
                        unit.getId(), installmentMonths, installmentPrice);
            }
        }

        // Create a new line item — lock snapshotPrice at current price
        CartItem newItem = CartItem.builder()
                .cart(cart)
                .productUnit(unit)
                .qty(request.qty())
                .snapshotPrice(unitPrice)
                .buyerNote(request.buyerNote())
                .paymentType(paymentType)
                .installmentType(installmentType)
                .installmentPrice(installmentPrice)
                .installmentMonths(installmentMonths)
                .build();
        cartItemRepository.save(newItem);
        // Keep the in-memory collection in step with the DB — buildCartResponse reads
        // cart.getItems(), which is not refreshed on its own once it has been loaded.
        cart.getItems().add(newItem);
        log.info("Added cart item to doctor {}'s cart: productUnit={} qty={} paymentType={} installmentMonths={} snapshotPrice={}",
                doctorId, unit.getId(), request.qty(), paymentType, installmentMonths, unitPrice);

        // 5. Extend cart TTL on every interaction
        extendCartExpiry(cart);

        return buildCartResponse(cart);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UPDATE ITEM
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Updates the quantity (and optionally the buyer note) of an existing cart item.
     * Re-checks stock against the new quantity.
     *
     * @param doctorId  UUID of the authenticated doctor
     * @param itemId    UUID of the cart item to update
     * @param request   contains new qty and optional buyerNote
     * @return          the updated full cart
     */
    @Transactional
    public CartResponse updateItem(UUID doctorId, UUID itemId, UpdateCartItemRequest request) {
        log.debug("Updating cart item: doctor={} item={} newQty={}", doctorId, itemId, request.qty());

        Cart cart = getActiveCartOrThrow(doctorId);

        CartItem item = cartItemRepository.findByIdAndCartId(itemId, cart.getId())
                .orElseThrow(() -> {
                    log.warn("Cart item not found: doctor={} cart={} item={}", doctorId, cart.getId(), itemId);
                    return new DocStoreException(
                            HttpStatus.NOT_FOUND,
                            ApiErrorCodes.NOT_FOUND,
                            "Cart item not found");
                });

        ProductUnit unit = item.getProductUnit();

        // Re-check stock against the new quantity
        if (unit.getQuantityInStock() < request.qty()) {
            log.warn("Insufficient stock: doctor={} productUnit={} requested={} available={}",
                    doctorId, unit.getId(), request.qty(), unit.getQuantityInStock());
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.INSUFFICIENT_STOCK,
                    "Requested qty (" + request.qty() + ") exceeds available stock (" + unit.getQuantityInStock() + ")");
        }

        int previousQty = item.getQty();
        item.setQty(request.qty());
        if (request.buyerNote() != null) {
            item.setBuyerNote(request.buyerNote());
        }

        cartItemRepository.save(item);
        extendCartExpiry(cart);

        log.info("Updated cart item {} qty {} -> {} for doctor {}", itemId, previousQty, request.qty(), doctorId);
        return buildCartResponse(cart);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // REMOVE ITEM
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Removes a single item from the cart.
     *
     * @param doctorId  UUID of the authenticated doctor
     * @param itemId    UUID of the cart item to remove
     * @return          the updated full cart (may have 0 items)
     */
    @Transactional
    public CartResponse removeItem(UUID doctorId, UUID itemId) {
        log.debug("Removing cart item: doctor={} item={}", doctorId, itemId);

        Cart cart = getActiveCartOrThrow(doctorId);

        CartItem item = cartItemRepository.findByIdAndCartId(itemId, cart.getId())
                .orElseThrow(() -> {
                    log.warn("Cart item not found: doctor={} cart={} item={}", doctorId, cart.getId(), itemId);
                    return new DocStoreException(
                            HttpStatus.NOT_FOUND,
                            ApiErrorCodes.NOT_FOUND,
                            "Cart item not found");
                });

        cartItemRepository.delete(item);
        // Remove from in-memory list so buildCartResponse reflects the deletion
        cart.getItems().remove(item);
        extendCartExpiry(cart);

        log.info("Removed cart item {} from doctor {}'s cart", itemId, doctorId);
        return buildCartResponse(cart);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GET CART
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Returns the doctor's active cart grouped by merchant.
     * Returns an empty cart response if no active cart exists.
     *
     * @param doctorId  UUID of the authenticated doctor
     * @return          CartResponse grouped by merchant
     */
    @Transactional(readOnly = true)
    public CartResponse getCart(UUID doctorId) {

        Optional<Cart> cartOpt = cartRepository.findActiveByUserId(doctorId, Instant.now());
        if (cartOpt.isEmpty()) {
            log.debug("No active cart for doctor {} — returning empty cart", doctorId);
            // Return an empty cart representation — no error
            return new CartResponse(null, List.of(), BigDecimal.ZERO, 0, null);
        }

        CartResponse response = buildCartResponse(cartOpt.get());
        log.debug("Loaded cart for doctor {}: cart={} items={} grandTotal={}",
                doctorId, response.cartId(), response.totalItemCount(), response.grandTotal());
        return response;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // VALIDATE CART (pre-checkout)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Critical pre-checkout validation.
     *
     * Re-fetches the live price and stock for every item and compares:
     * - Price drift: live price != snapshotPrice → added to priceChanges list
     * - Stock shortfall: live stock < item.qty → added to outOfStockItems list
     *
     * If both lists are empty → valid = true → proceed to checkout.
     * If either list is non-empty → valid = false → doctor must review before checkout.
     *
     * NOTE: This method does NOT update snapshotPrices. That is intentional.
     * The doctor must confirm price changes via the frontend, and the order service
     * will apply the confirmed prices at order creation time.
     *
     * @param doctorId  UUID of the authenticated doctor
     * @return          CartValidationResponse with valid flag and any issues found
     */
    @Transactional(readOnly = true)
    public CartValidationResponse validateCart(UUID doctorId) {

        Cart cart = getActiveCartOrThrow(doctorId);

        List<PriceChangeDto>    priceChanges    = new ArrayList<>();
        List<OutOfStockItemDto> outOfStockItems = new ArrayList<>();

        for (CartItem item : cart.getItems()) {
            ProductUnit liveUnit = item.getProductUnit();
            BigDecimal  livePrice = resolveUnitPrice(liveUnit);

            // Check price drift
            if (livePrice.compareTo(item.getSnapshotPrice()) != 0) {
                priceChanges.add(cartMapper.toPriceChangeDto(item, livePrice));
                log.debug("Price drift detected for cartItem {}: snapshot={}, live={}",
                        item.getId(), item.getSnapshotPrice(), livePrice);
            }

            // Check stock
            if (liveUnit.getQuantityInStock() < item.getQty()) {
                outOfStockItems.add(cartMapper.toOutOfStockItemDto(item));
                log.debug("Insufficient stock for cartItem {}: requested={}, available={}",
                        item.getId(), item.getQty(), liveUnit.getQuantityInStock());
            }
        }

        boolean valid = priceChanges.isEmpty() && outOfStockItems.isEmpty();
        if (valid) {
            log.info("Cart validation for doctor {}: valid=true, items={}", doctorId, cart.getItems().size());
        } else {
            log.warn("Cart validation FAILED for doctor {}: priceChanges={}, outOfStock={}",
                    doctorId, priceChanges.size(), outOfStockItems.size());
        }

        return new CartValidationResponse(valid, priceChanges, outOfStockItems);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // CLEAR CART (called by OrderService after successful order creation)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Soft-deletes the cart by setting deletedAt.
     * Called by OrderService after a successful order is confirmed.
     *
     * @param cartId  UUID of the cart to clear
     */
    @Transactional
    public void clearCart(UUID cartId) {
        Cart cart = cartRepository.findById(cartId)
                .orElseThrow(() -> {
                    log.warn("Cannot clear cart — not found: cart={}", cartId);
                    return new DocStoreException(
                            HttpStatus.NOT_FOUND,
                            ApiErrorCodes.NOT_FOUND,
                            "Cart not found");
                });

        cartRepository.delete(cart);
        log.info("Cart {} cleared (soft-deleted) after order creation", cartId);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // INTERNAL HELPERS
    // ─────────────────────────────────────────────────────────────────────────


//    /**
//     * returns the total price of the given cart
//     */
//    public BigDecimal getCartTotalPrice(CartResponse cartResponse){
//        BigDecimal totalPrice = BigDecimal.valueOf(0);
//        cartResponse.merchantGroups().forEach(merchantGroupResponse -> {
//            totalPrice.add(merchantGroupResponse.subtotal());
//        });
//        return totalPrice;
//    }


    /**
     * Loads the active cart for the doctor or throws 404.
     */
    private Cart getActiveCartOrThrow(UUID doctorId) {
        return cartRepository.findActiveByUserId(doctorId, Instant.now())
                .orElseThrow(() -> {
                    log.warn("No active cart found: doctor={}", doctorId);
                    return new DocStoreException(
                            HttpStatus.NOT_FOUND,
                            ApiErrorCodes.NOT_FOUND,
                            "No active cart found for this doctor");
                });
    }

    /**
     * Loads the active cart or creates a new one if none exists.
     *
     * <p>Also reconciles the "two active carts" state on the way through: nothing in the
     * schema stops two concurrent requests from both finding no cart and both creating
     * one (the expiry-based definition of "active" rules out a partial unique index).
     * When that happens the newest cart wins and the older ones are soft-deleted here,
     * on the next write, so a doctor cannot stay stuck with an ambiguous cart.
     */
    private Cart getOrCreateCart(UUID doctorId) {
        List<Cart> activeCarts = cartRepository.findActiveCartsByUserId(doctorId, Instant.now());

        if (activeCarts.size() > 1) {
            // Newest first (see the repository's ORDER BY) — keep [0], retire the rest.
            List<Cart> stale = activeCarts.subList(1, activeCarts.size());
            stale.forEach(Cart::softDelete);
            cartRepository.saveAll(stale);
            log.warn("Doctor {} had {} active carts — kept {} and soft-deleted {}",
                    doctorId, activeCarts.size(), activeCarts.get(0).getId(),
                    stale.stream().map(Cart::getId).toList());
        }

        if (!activeCarts.isEmpty()) {
            return activeCarts.get(0);
        }

        User doctor = userRepository.findById(doctorId)
                .orElseThrow(() -> {
                    log.warn("Cannot create cart — doctor not found: doctor={}", doctorId);
                    return new DocStoreException(
                            HttpStatus.NOT_FOUND,
                            ApiErrorCodes.USER_NOT_FOUND,
                            "Doctor not found");
                });

        Cart newCart = Cart.builder()
                .user(doctor)
                .expiresAt(Instant.now().plus(cartTtlHours, ChronoUnit.HOURS))
                .build();

        Cart saved = cartRepository.save(newCart);
        log.info("Created new cart {} for doctor {}", saved.getId(), doctorId);
        return saved;
    }

    /**
     * Extends the cart's expiry by cartTtlHours from now.
     * Called on every mutation to keep the cart alive during an active session.
     */
    private void extendCartExpiry(Cart cart) {
        cart.setExpiresAt(Instant.now().plus(cartTtlHours, ChronoUnit.HOURS));
        cartRepository.save(cart);
        log.debug("Extended cart {} expiry to {}", cart.getId(), cart.getExpiresAt());
    }

    /**
     * Resolves the effective price for a product unit.
     * If a discount_price is set, it takes precedence over the regular price.
     *
     * Adjust this method if your ProductUnit has a different price field structure.
     */
    private BigDecimal resolveUnitPrice(ProductUnit unit) {
        if (unit.getDiscountPrice() != null
                && unit.getDiscountPrice().compareTo(BigDecimal.ZERO) > 0) {
            return unit.getDiscountPrice();
        }
        return unit.getPrice();
    }

    /**
     * Splits the merchant-entered, per-unit Non-Financed Installment price evenly across the
     * doctor-chosen number of months. The merchant's installment price is billed as-is — the
     * system never adds a markup here (commission is deducted later, per monthly payment, at
     * settlement time — see {@code SettlementService}).
     */
    private BigDecimal resolveInstallmentMonthlyPrice(ProductUnit unit, int months) {
        if (unit.getProduct().getInstallmentConfig() == null
                || !unit.getProduct().getInstallmentConfig().isAvailable()) {
            log.warn("Installments not available for product: productUnit={} product={}",
                    unit.getId(), unit.getProduct().getId());
            // Specific error code (not DocStoreException.badRequest's generic BAD_REQUEST, and not
            // INSTALLMENT_NOT_ELIGIBLE — that one means "this card/payment method isn't eligible",
            // a different situation) so the frontend/GlobalExceptionHandler can resolve it to a
            // translated, user-facing message instead of a generic or mismatched one.
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.PRODUCT_INSTALLMENT_NOT_AVAILABLE,
                    "Installments are not available for this product");
        }
        if (unit.getInstallmentPrice() == null) {
            log.warn("Installment price not configured: productUnit={}", unit.getId());
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.INVALID_INSTALLMENT_PRICE,
                    "Installment price is not configured for this product unit");
        }
        return unit.getInstallmentPrice().divide(BigDecimal.valueOf(months), 2, RoundingMode.HALF_UP);
    }

    /**
     * Ensures the product unit's parent product is in LIVE status.
     * Prevents doctors from adding pending/suspended products to their cart.
     */
    private void validateProductUnitIsActive(ProductUnit unit) {

        if (!ProductStatus.ACTIVE.equals(unit.getProduct().getStatus())) {
            log.warn("Product not available for purchase: productUnit={} product={} status={}",
                    unit.getId(), unit.getProduct().getId(), unit.getProduct().getStatus());
            throw new DocStoreException(
                    HttpStatus.CONFLICT,
                    ApiErrorCodes.PRODUCT_NOT_AVAILABLE,
                    "Product is not available for purchase (status: " + unit.getProduct().getStatus().name() + ")");
        }
    }

    /**
     * Builds the full CartResponse from a Cart entity.
     *
     * Groups items by merchant ID, computes per-group subtotals and the grand total.
     * Passes the live price alongside each item for the frontend to detect drift visually
     * (before the doctor explicitly calls /validate).
     */
    private CartResponse buildCartResponse(Cart cart) {

        // Re-fetch items to ensure we have the latest state after mutations
        List<CartItem> items = cart.getItems();

        // Group items by merchant ID
        Map<UUID, List<CartItem>> byMerchant = items.stream()
                .collect(Collectors.groupingBy(
                        item -> item.getProductUnit().getProduct().getMerchant().getId()
                ));

        List<CartMerchantGroupResponse> groups = byMerchant.entrySet().stream()
                .map(entry -> {
                    UUID merchantId = entry.getKey();
                    List<CartItem> merchantItems = entry.getValue();

                    // Use the first item's merchant for store nameEn
                    String storeName = merchantItems.get(0)
                            .getProductUnit().getProduct().getMerchant().getStoreName();

                    List<CartItemResponse> itemResponses = merchantItems.stream()
                            .map(item -> cartMapper.toCartItemResponse(
                                    item,
                                    resolveUnitPrice(item.getProductUnit())))
                            .toList();

                    BigDecimal subtotal = itemResponses.stream()
                            .map(CartItemResponse::lineTotal)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    return new CartMerchantGroupResponse(merchantId, storeName, itemResponses, subtotal);
                })
                .toList();

        BigDecimal grandTotal = groups.stream()
                .map(CartMerchantGroupResponse::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        int totalItemCount = items.size();

        log.debug("Built cart response: cart={} merchants={} items={} grandTotal={}",
                cart.getId(), groups.size(), totalItemCount, grandTotal);
        return new CartResponse(cart.getId(), groups, grandTotal, totalItemCount, cart.getExpiresAt());
    }
}