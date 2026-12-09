package com.qicard.docstore.modules.catalog.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.catalog.dto.request.*;
import com.qicard.docstore.modules.catalog.dto.response.*;
import com.qicard.docstore.modules.catalog.entity.*;
import com.qicard.docstore.modules.catalog.enums.ProductStatus;
import com.qicard.docstore.modules.catalog.mapper.ProductMapper;
import com.qicard.docstore.modules.catalog.repository.*;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.orders.entity.Order;
import com.qicard.docstore.modules.orders.enums.OrderItemStatus;
import com.qicard.docstore.modules.orders.enums.OrderStatus;
import com.qicard.docstore.modules.orders.mapper.OrderMapper;
import com.qicard.docstore.modules.orders.repository.OrderItemRepository;
import com.qicard.docstore.modules.orders.repository.OrderRepository;
import com.qicard.docstore.modules.streaming.service.DashboardEventBus;
import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.users.entity.Speciality;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.repository.MerchantRepository;
import com.qicard.docstore.modules.users.repository.SpecialityRepository;
import com.qicard.docstore.modules.users.repository.UserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository               productRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderRepository orderRepository;
    private final ProductUnitRepository           productUnitRepository;
    private final DiscountTierRepository          discountTierRepository;
    private final ProductInstallmentConfigRepository installmentConfigRepository;
    private final MerchantRepository              merchantRepository;
    private final SpecialityRepository specialityRepository;
    private final UserRepository userRepository;
    private final BrandRepository brandRepository;
    private final ProductMapper                   productMapper;
    private final OrderMapper                      orderMapper;
    private final DashboardEventBus eventBus;

    // ── CREATE ────────────────────────────────────────────────────────────────

    @Transactional
    public ProductResponse create(UUID merchantId, CreateProductRequest req) {
        log.info("Creating product: merchant={} nameEn='{}' category={} units={} installmentsRequested={}",
                merchantId, req.getNameEn(), req.getCategory(),
                req.getUnits() != null ? req.getUnits().size() : 0,
                req.getInstallmentConfig() != null && Boolean.TRUE.equals(req.getInstallmentConfig().getAvailable()));

        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> {
                    log.warn("Create product rejected — merchant not found: merchant={}", merchantId);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.MERCHANT_NOT_FOUND,
                            "Merchant not found.");
                });

        Speciality category = specialityRepository.findByCode(req.getCategory())
                .orElseThrow(() -> {
                    log.warn("Create product rejected — category not found: merchant={} category={}",
                            merchantId, req.getCategory());
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.CATEGORY_NOT_FOUND,
                            "Category not found.");
                });

        Brand brand = brandRepository.findById(UUID.fromString(req.getBrandId()))
                .orElseThrow(() -> {
                    log.warn("Create product rejected — brand not found: merchant={} brand={}",
                            merchantId, req.getBrandId());
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.BRAND_NOT_FOUND,
                            "Brand not found.");
                });

        // Build root product — starts as DRAFT, goes to PENDING_REVIEW on submit
        Product product = Product.builder()
                .merchant(merchant)
                .nameEn(req.getNameEn())
                .nameAr(req.getNameAr())
                .descriptionEn(req.getDescriptionEn())
                .descriptionAr(req.getDescriptionAr())
                .category(category)
                .brand(brand)
                .countryOfOrigin(req.getCountryOfOrigin())
                .productLowStockThreshold(req.getProductLowStockThreshold())
                .imagesUrls(req.getImagesUrls())
                .units(new ArrayList<>())
                // No Flutter client ever calls POST .../submit — creating a product IS the
                // submission. Straight to PENDING_REVIEW so it actually reaches the admin
                // queue (the alternative, defaulting to DRAFT, would leave every new product
                // stuck forever with nothing to transition it out of DRAFT).
                .status(ProductStatus.PENDING_REVIEW)
                .build();
        product.createNow();
        product = productRepository.save(product);

        boolean installmentEnabled = req.getInstallmentConfig() != null
                && Boolean.TRUE.equals(req.getInstallmentConfig().getAvailable());

        // Build units + their discount tiers
        for (ProductUnitDTO uReq : req.getUnits()) {

            if (uReq.getSku() != null && productUnitRepository.existsBySku(uReq.getSku())) {
                log.warn("Create product rejected — SKU already in use: merchant={} sku={}", merchantId, uReq.getSku());
                throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.SKU_TAKEN,
                        "SKU '" + uReq.getSku() + "' is already in use.");
            }
            requireInstallmentPriceIfEnabled(installmentEnabled, uReq.getInstallmentPrice());

            ProductUnit unit = ProductUnit.builder()
                    .product(product)
                    .unitType(uReq.getUnitType())
                    .price(uReq.getPrice())
                    .quantityInStock(uReq.getQuantityInStock() != null ? uReq.getQuantityInStock() : 0)
                    .sku(uReq.getSku())
                    .discountPrice(uReq.getDiscountPrice())
                    .piecesPerBox(uReq.getPiecesPerBox())
                    .installmentPrice(uReq.getInstallmentPrice())
                    .build();
            unit = productUnitRepository.save(unit);
            product.getUnits().add(unit);
            log.debug("Unit created: product={} unit={} type={} price={} stock={} tiers={}",
                    product.getId(), unit.getId(), uReq.getUnitType(), uReq.getPrice(),
                    unit.getQuantityInStock(), uReq.getDiscountTiers() != null ? uReq.getDiscountTiers().size() : 0);

            DiscountTier tier;
            if (uReq.getDiscountTiers() != null) {
                for (DiscountTierDTO tReq : uReq.getDiscountTiers()) {
                    tier = DiscountTier.builder()
                            .productUnit(unit)
                            .minQty(tReq.getMinQty())
                            .discountPct(tReq.getDiscountPct())
                            .build();
                    tier = discountTierRepository.save(tier);
                    unit.getDiscountTiers().add(tier);
                }
            }
        }

        // Build installment config if provided
        ProductInstallmentConfig config;
        if (req.getInstallmentConfig() != null) {
            InstallmentConfigDTO ic = req.getInstallmentConfig();
            config = ProductInstallmentConfig.builder()
                    .product(product)
                    .available(ic.getAvailable() != null && ic.getAvailable())
                    .type(ic.getType() != null ? ic.getType() : InstallmentType.NON_FINANCED)
                    .build();
            config = installmentConfigRepository.save(config);
            product.setInstallmentConfig(config);
            log.debug("Installment config created: product={} available={} type={}",
                    product.getId(), config.isAvailable(), config.getType());
        }

        // Re-fetch with all relationships populated
        log.info("Product created: product={} merchant={} units={} status={}",
                product.getId(), merchantId, product.getUnits().size(), product.getStatus());
        ProductResponse response = productMapper.toResponse(productRepository.findById(product.getId()).orElseThrow());
        eventBus.publishProductSubmitted(merchantId, response);
        return response;
    }

    // ── READ (single) ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public ProductResponse getById(UUID productId) {
        log.debug("Fetching product: product={}", productId);
        return productMapper.toResponse(findOrThrow(productId));
    }

    // ── READ (paginated list) ─────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Page<ProductResponse> getAll(
            UUID          merchantId,
            ProductStatus status,
            String        category,
            Pageable      pageable
    ) {
        log.debug("Listing products: merchant={} status={} category={} page={} size={}",
                merchantId, status, category, pageable.getPageNumber(), pageable.getPageSize());
        return productRepository
                .findAllFiltered(merchantId, status, category, pageable)
                .map(productMapper::toResponse);
    }

    // ── UPDATE (core fields) ──────────────────────────────────────────────────

    @Transactional
    public ProductResponse update(UUID productId, UpdateProductRequest req) {
        log.info("Updating product: product={}", productId);

        Product product = findOrThrow(productId);

        if (req.getNameEn()        != null) product.setNameEn(req.getNameEn());
        if (req.getNameAr()        != null) product.setNameAr(req.getNameAr());
        if (req.getDescriptionEn() != null) product.setDescriptionEn(req.getDescriptionEn());
        if (req.getDescriptionAr() != null) product.setDescriptionAr(req.getDescriptionAr());
        if (req.getCategory()    != null) {
            Speciality category = specialityRepository.findByCode(req.getCategory())
                    .orElseThrow(() -> {
                        log.warn("Update product rejected — category not found: product={} category={}",
                                productId, req.getCategory());
                        return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.NOT_FOUND,
                                "Category not found.");
                    });
            product.setCategory(category);
        }
        if(req.getBrandId() != null){
            Brand brand = brandRepository.findById(UUID.fromString(req.getBrandId()))
                    .orElseThrow(() -> {
                        log.warn("Update product rejected — brand not found: product={} brand={}",
                                productId, req.getBrandId());
                        return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.NOT_FOUND,
                                "Brand not found.");
                    });
            product.setBrand(brand);
        }
        if(req.getCountryOfOrigin() != null){
            product.setCountryOfOrigin(req.getCountryOfOrigin());
        }
        if(req.getProductLowStockThreshold() != null){
            product.setProductLowStockThreshold(req.getProductLowStockThreshold());
        }
        if(req.getImagesUrls() != null){
            product.setImagesUrls(req.getImagesUrls());
        }

        // Editing a LIVE or REJECTED product invalidates its prior review —
        // it goes back to the admin queue and stays hidden from doctors until
        // re-approved. DRAFT/PENDING_REVIEW products aren't visible yet anyway,
        // so editing them doesn't need to change their status.
        boolean resubmitted = false;
        if (product.getStatus() == ProductStatus.ACTIVE || product.getStatus() == ProductStatus.REJECTED) {
            log.info("Product {} edited while {} — sending back to PENDING_REVIEW", productId, product.getStatus());
            product.setStatus(ProductStatus.PENDING_REVIEW);
            product.setReviewedBy(null);
            product.setReviewNote(null);
            product.setReviewedAt(null);
            resubmitted = true;
        }

        // Update installment config
        if (req.getInstallmentConfig() != null) {
            InstallmentConfigDTO ic = req.getInstallmentConfig();
            ProductInstallmentConfig config = installmentConfigRepository
                    .findByProductId(productId)
                    .orElseGet(() -> ProductInstallmentConfig.builder()
                            .product(product)
                            .build());
            config.setAvailable(ic.getAvailable());
            if (ic.getType() != null) config.setType(ic.getType());
            installmentConfigRepository.save(config);
        }

        product.updateNow();
        productRepository.save(product);
        log.info("Product updated: product={} resubmittedForReview={}", productId, resubmitted);
        ProductResponse response = productMapper.toResponse(productRepository.findById(productId).orElseThrow());
        if (resubmitted) {
            eventBus.publishProductSubmitted(product.getMerchant().getId(), response);
        }
        return response;
    }

    // ── UPDATE unit ───────────────────────────────────────────────────────────

    @Transactional
    public ProductResponse updateUnit(UUID productId, UUID unitId, @Valid UpdateProductUnitRequest req) {
        log.info("Updating product unit: product={} unit={}", productId, unitId);

        findOrThrow(productId); // ensure product exists and is visible

        ProductUnit unit = productUnitRepository.findByIdAndProductId(unitId, productId)
                .orElseThrow(() -> {
                    log.warn("Product unit not found: product={} unit={}", productId, unitId);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.PRODUCT_UNIT_NOT_FOUND,
                            "Unit not found for this product.");
                });

        if (req.getSku() != null
                && !req.getSku().equals(unit.getSku())
                && productUnitRepository.existsBySkuAndIdNot(req.getSku(), unitId)) {
            log.warn("Update unit rejected — SKU already in use: product={} unit={} sku={}", productId, unitId, req.getSku());
            throw new DocStoreException( HttpStatus.CONFLICT, ApiErrorCodes.SKU_TAKEN,
                    "SKU '" + req.getSku() + "' is already in use.");
        }

        // Update ALL fields
        var previousStock = unit.getQuantityInStock();
        var previousPrice = unit.getPrice();
        boolean stockChanged = req.getQuantityInStock() != null && req.getQuantityInStock() != unit.getQuantityInStock();

        if (req.getPrice() != null) unit.setPrice(req.getPrice());
        if (req.getQuantityInStock() != null) unit.setQuantityInStock(req.getQuantityInStock());
        if (req.getPiecesPerBox() != null) unit.setPiecesPerBox(req.getPiecesPerBox());
        unit.setDiscountPrice(req.getDiscountPrice());
        unit.setSku(req.getSku());
        if (req.getInstallmentPrice() != null) unit.setInstallmentPrice(req.getInstallmentPrice());

        productUnitRepository.save(unit);
        log.info("Product unit updated: product={} unit={} stock {} -> {} price {} -> {}",
                productId, unitId, previousStock, unit.getQuantityInStock(), previousPrice, unit.getPrice());
        if (stockChanged) {
            eventBus.publishStockChanged(unit);
        }
        return productMapper.toResponse(productRepository.findById(productId).orElseThrow());
    }
    // ── ADD discount tier to a unit ───────────────────────────────────────────

    @Transactional
    public ProductResponse addDiscountTier(
            UUID productId, UUID unitId,
            DiscountTierDTO req) {

        findOrThrow(productId);
        ProductUnit unit = productUnitRepository.findByIdAndProductId(unitId, productId)
                .orElseThrow(() -> {
                    log.warn("Product unit not found: product={} unit={}", productId, unitId);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.PRODUCT_UNIT_NOT_FOUND,
                            "Unit not found for this product.");
                });

        DiscountTier tier = DiscountTier.builder()
                .productUnit(unit)
                .minQty(req.getMinQty())
                .discountPct(req.getDiscountPct())
                .build();
        discountTierRepository.save(tier);
        log.info("Discount tier added: product={} unit={} minQty={} discountPct={}",
                productId, unitId, req.getMinQty(), req.getDiscountPct());

        return productMapper.toResponse(productRepository.findById(productId).orElseThrow());
    }

    // ── UPDATE discount tier ──────────────────────────────────────────────────

    @Transactional
    public ProductResponse updateDiscountTier(
            UUID productId, UUID unitId, UUID tierId,
            DiscountTierDTO req) {

        findOrThrow(productId);
        productUnitRepository.findByIdAndProductId(unitId, productId)
                .orElseThrow(() -> {
                    log.warn("Product unit not found: product={} unit={}", productId, unitId);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.PRODUCT_UNIT_NOT_FOUND,
                            "Unit not found for this product.");
                });

        DiscountTier tier = discountTierRepository.findByIdAndProductUnitId(tierId, unitId)
                .orElseThrow(() -> {
                    log.warn("Discount tier not found: unit={} tier={}", unitId, tierId);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.TIER_NOT_FOUND,
                            "Discount tier not found for this unit.");
                });

        if (req.getMinQty()     != null) tier.setMinQty(req.getMinQty());
        if (req.getDiscountPct() != null) tier.setDiscountPct(req.getDiscountPct());

        discountTierRepository.save(tier);
        log.info("Discount tier updated: product={} unit={} tier={} minQty={} discountPct={}",
                productId, unitId, tierId, tier.getMinQty(), tier.getDiscountPct());
        return productMapper.toResponse(productRepository.findById(productId).orElseThrow());
    }

    // ── DELETE discount tier ──────────────────────────────────────────────────

    @Transactional
    public void deleteDiscountTier(UUID productId, UUID unitId, UUID tierId) {

        findOrThrow(productId);
        productUnitRepository.findByIdAndProductId(unitId, productId)
                .orElseThrow(() -> {
                    log.warn("Product unit not found: product={} unit={}", productId, unitId);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.PRODUCT_UNIT_NOT_FOUND,
                            "Unit not found for this product.");
                });

        DiscountTier tier = discountTierRepository.findByIdAndProductUnitId(tierId, unitId)
                .orElseThrow(() -> {
                    log.warn("Discount tier not found: unit={} tier={}", unitId, tierId);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.TIER_NOT_FOUND,
                            "Discount tier not found for this unit.");
                });

        discountTierRepository.delete(tier);
        log.info("Discount tier deleted: product={} unit={} tier={}", productId, unitId, tierId);
    }

    // ── SUBMIT for review ─────────────────────────────────────────────────────

    @Transactional
    public ProductResponse submitForReview(UUID productId) {

        Product product = findOrThrow(productId);

        if (product.getStatus() != ProductStatus.DRAFT
                && product.getStatus() != ProductStatus.REJECTED) {
            log.warn("Submit for review rejected: product={} status={}", productId, product.getStatus());
            throw new DocStoreException(HttpStatus.UNPROCESSABLE_ENTITY, ApiErrorCodes.INVALID_STATUS,
                    "Only DRAFT products can be submitted for review.");
        }
        if (product.getUnits().isEmpty()) {
            log.warn("Submit for review rejected — product has no units: product={}", productId);
            throw new DocStoreException(HttpStatus.UNPROCESSABLE_ENTITY, ApiErrorCodes.NO_UNITS,
                    "Product must have at least one unit before submitting.");
        }

        product.setStatus(ProductStatus.PENDING_REVIEW);
        product.setReviewedBy(null);
        product.setReviewNote(null);
        product.setReviewedAt(null);
        productRepository.save(product);
        log.info("Product submitted for review: product={}", productId);
        ProductResponse response = productMapper.toResponse(product);
        eventBus.publishProductSubmitted(product.getMerchant().getId(), response);
        return response;
    }

    // ── APPROVE / REJECT (Admin / Support) ───────────────────────────────────

    @Transactional
    public ProductResponse approve(UUID productId, UUID reviewerId) {
        Product product = findOrThrow(productId);
        if (product.getStatus() != ProductStatus.PENDING_REVIEW) {
            log.warn("Review rejected — product not PENDING_REVIEW: product={} status={} reviewer={}",
                    productId, product.getStatus(), reviewerId);
            throw new DocStoreException(HttpStatus.UNPROCESSABLE_ENTITY, ApiErrorCodes.INVALID_STATUS,
                    "Only PENDING_REVIEW products can be approved.");
        }
        product.setStatus(ProductStatus.ACTIVE);
        stampReview(product, reviewerId, null);
        productRepository.save(product);
        log.info("Product approved: product={} reviewer={}", productId, reviewerId);
        ProductResponse response = productMapper.toResponse(product);
        eventBus.publishProductReviewed(product.getMerchant().getId(), response);
        return response;
    }

    @Transactional
    public ProductResponse reject(UUID productId, UUID reviewerId, String reviewNote) {
        Product product = findOrThrow(productId);
        if (product.getStatus() != ProductStatus.PENDING_REVIEW) {
            log.warn("Review rejected — product not PENDING_REVIEW: product={} status={} reviewer={}",
                    productId, product.getStatus(), reviewerId);
            throw new DocStoreException(HttpStatus.UNPROCESSABLE_ENTITY, ApiErrorCodes.INVALID_STATUS,
                    "Only PENDING_REVIEW products can be rejected.");
        }
        product.setStatus(ProductStatus.REJECTED);
        stampReview(product, reviewerId, reviewNote);
        productRepository.save(product);
        log.info("Product rejected: product={} reviewer={} note='{}'", productId, reviewerId, reviewNote);
        ProductResponse response = productMapper.toResponse(product);
        eventBus.publishProductReviewed(product.getMerchant().getId(), response);
        return response;
    }

    private void stampReview(Product product, UUID reviewerId, String reviewNote) {
        User reviewer = userRepository.findById(reviewerId)
                .orElseThrow(() -> {
                    log.warn("Review rejected — reviewer not found: product={} reviewer={}", product.getId(), reviewerId);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND,
                            "Reviewer not found.");
                });
        product.setReviewedBy(reviewer);
        product.setReviewNote(reviewNote);
        product.setReviewedAt(java.time.OffsetDateTime.now());
    }

    // ── SUSPEND / UNSUSPEND ───────────────────────────────────────────────────

    @Transactional
    public ProductResponse suspend(UUID productId) {
        Product product = findOrThrow(productId);
        log.info("Suspending product: product={} previousStatus={}", productId, product.getStatus());
        product.setStatus(ProductStatus.INACTIVE);
        productRepository.save(product);
        log.warn("Product suspended: product={}", productId);
        return productMapper.toResponse(product);
    }

    @Transactional
    public ProductResponse unsuspend(UUID productId) {
        Product product = findOrThrow(productId);
        if (product.getStatus() != ProductStatus.INACTIVE) {
            log.warn("Unsuspend rejected — product not INACTIVE: product={} status={}", productId, product.getStatus());
            throw new DocStoreException(HttpStatus.UNPROCESSABLE_ENTITY, ApiErrorCodes.INVALID_STATUS,
                    "Only SUSPENDED products can be unsuspended.");
        }
        product.setStatus(ProductStatus.ACTIVE);
        productRepository.save(product);
        log.info("Product unsuspended: product={}", productId);
        return productMapper.toResponse(product);
    }

    // ── DELETE (soft) ─────────────────────────────────────────────────────────

    @Transactional
    public void deleteProduct(UUID productId) {
        log.info("Deleting product (soft): product={}", productId);
        Product product = findOrThrow(productId);
        product.softDelete(); // BaseEntity soft-delete sets deletedAt = now()
        product.setStatus(ProductStatus.DELETED);
        orderItemRepository.findByProductIdAndStatus(
                productId,
                OrderItemStatus.NEW
        ).forEach(item -> {
            // Restore stock only for NEW items (SHIPPED items are already out)
            if (item.getStatus() == OrderItemStatus.NEW) {
                ProductUnit unit = item.getProductUnit();
                unit.setQuantityInStock(unit.getQuantityInStock() + item.getQty());
                productUnitRepository.save(unit);
                eventBus.publishStockChanged(unit);
            }

            log.info("Product {} deleted — marking order item {} (order {}) as DELETED_PRODUCT",
                    productId, item.getId(), item.getOrder().getId());
            item.setStatus(OrderItemStatus.DELETED_PRODUCT);
            orderItemRepository.save(item);
            eventBus.publishOrderStatusChanged(item.getMerchant().getId(), item.getId(), OrderItemStatus.DELETED_PRODUCT,
                    orderMapper.toMerchantOrderResponse(item.getOrder(), item.getMerchant().getId()));

            // Check if all items in this order are now terminal
            // and promote Order.status to CANCELLED if so
            Order order = item.getOrder();
            boolean allTerminal = order.getItems().stream()
                    .allMatch(i ->
                            i.getStatus() == OrderItemStatus.CANCELLED      ||
                                    i.getStatus() == OrderItemStatus.DELETED_PRODUCT ||
                                    i.getStatus() == OrderItemStatus.DELIVERED
                    );
            if (allTerminal && order.getStatus() != OrderStatus.CANCELLED) {
                log.info("Order {} auto-cancelled — every item is terminal after deleting product {}",
                        order.getId(), productId);
                order.setStatus(OrderStatus.CANCELLED);
                orderRepository.save(order);
            }

        });

        productRepository.save(product);
        log.warn("Product deleted (soft): product={} — NEW order items marked DELETED_PRODUCT", productId);
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * When a product's installment config is enabled, every unit must carry its own
     * merchant-entered installment price — it is a distinct field from {@code price}, not
     * derived from it, and the system never fills it in with a computed value.
     */
    private void requireInstallmentPriceIfEnabled(boolean installmentEnabled, java.math.BigDecimal installmentPrice) {
        if (installmentEnabled && installmentPrice == null) {
            log.warn("Rejected — installmentPrice missing while installments are enabled");
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.INVALID_INSTALLMENT_PRICE,
                    "installmentPrice is required for every unit when installments are enabled for this product.");
        }
    }

    private Product findOrThrow(UUID productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> {
                    String notFoundMsg = "Product with ID " + productId + " was not found.";
                    log.warn("Lookup failed [{}]: {}", ApiErrorCodes.PRODUCT_NOT_FOUND, notFoundMsg);
                    return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.PRODUCT_NOT_FOUND, notFoundMsg);
                });
    }

    public void deleteUnit(UUID productId, UUID unitId) {
        findOrThrow(productId); // ensure product exists and is visible

        try{
            productUnitRepository.deleteById(unitId);
            log.info("Product unit deleted: product={} unit={}", productId, unitId);
        }catch (Exception e){
            log.warn("Failed to delete product unit: product={} unit={} cause={}", productId, unitId, e.toString());
            throw new DocStoreException( HttpStatus.NOT_FOUND, ApiErrorCodes.NOT_FOUND,
                    "Unit not found for this product.");
        }
    }

    @Transactional
    public ProductResponse addUnit(UUID productId, @Valid ProductUnitDTO uReq) {
        log.info("Adding unit to product: product={} type={}", productId, uReq.getUnitType());
        // Build root product — starts as DRAFT, goes to PENDING_REVIEW on submit
        Product product  = findOrThrow(productId); // ensure product exists and is visible

        if (uReq.getSku() != null && productUnitRepository.existsBySku(uReq.getSku())) {
            log.warn("Add unit rejected — SKU already in use: product={} sku={}", productId, uReq.getSku());
            throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.SKU_TAKEN,
                    "SKU '" + uReq.getSku() + "' is already in use.");
        }
        boolean installmentEnabled = product.getInstallmentConfig() != null
                && product.getInstallmentConfig().isAvailable();
        requireInstallmentPriceIfEnabled(installmentEnabled, uReq.getInstallmentPrice());

        ProductUnit unit = ProductUnit.builder()
                .product(product)
                .unitType(uReq.getUnitType())
                .price(uReq.getPrice())
                .quantityInStock(uReq.getQuantityInStock() != null ? uReq.getQuantityInStock() : 0)
                .sku(uReq.getSku())
                .discountPrice(uReq.getDiscountPrice())
                .piecesPerBox(uReq.getPiecesPerBox())
                .installmentPrice(uReq.getInstallmentPrice())
                .build();
        unit = productUnitRepository.save(unit);
        product.getUnits().add(unit);
        DiscountTier tier;
        if (uReq.getDiscountTiers() != null) {
            for (DiscountTierDTO tReq : uReq.getDiscountTiers()) {
                tier = DiscountTier.builder()
                        .productUnit(unit)
                        .minQty(tReq.getMinQty())
                        .discountPct(tReq.getDiscountPct())
                        .build();
                tier = discountTierRepository.save(tier);
                unit.getDiscountTiers().add(tier);
            }
        }
        // Re-fetch with all relationships populated
        ProductResponse response = productMapper.toResponse(productRepository.save(product));
        log.info("Unit added: product={} unit={} totalUnits={}", productId, unit.getId(), product.getUnits().size());
        return response;
    }
}