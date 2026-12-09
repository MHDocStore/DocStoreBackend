package com.qicard.docstore.modules.catalog.service;

import com.qicard.docstore.modules.catalog.dto.request.ProductSearchRequest;
import com.qicard.docstore.modules.catalog.dto.response.FeedResponse;
import com.qicard.docstore.modules.catalog.dto.response.ProductFeedItemResponse;
import com.qicard.docstore.modules.catalog.entity.Product;
import com.qicard.docstore.modules.catalog.enums.FeedSection;
import com.qicard.docstore.modules.catalog.enums.ProductStatus;
import com.qicard.docstore.modules.catalog.mapper.FeedMapper;
import com.qicard.docstore.modules.catalog.repository.ProductSearchRepository;
import com.qicard.docstore.modules.catalog.repository.ProductUnitRepository;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.users.entity.Speciality;
import com.qicard.docstore.modules.users.entity.UserProfile;
import com.qicard.docstore.modules.users.repository.SpecialityRepository;
import com.qicard.docstore.modules.users.repository.UserProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FeedService {

    private static final int FEED_LIMIT = 10;

//    private static final BigDecimal EIGHT_PCT_RATE  = new BigDecimal("0.08");
//    private static final BigDecimal TWENTY_PCT_RATE = new BigDecimal("0.20");

    private final ProductSearchRepository productSearchRepository;
    private final ProductUnitRepository   productUnitRepository;
    private final UserProfileRepository   userProfileRepository;
    private final SpecialityRepository specialityRepository;
    private final FeedMapper              feedMapper;

    // =========================================================================
    // HOME FEED  —  GET /api/v1/catalog/feed
    // =========================================================================

    /**
     * Returns the three feed sections for the doctor's home screen.
     *
     * Feed personalisation now uses Product.category instead of specialityCode.
     * The doctor's category preference is resolved from their UserProfile → Speciality.tag,
     * which maps to the same string values stored in Product.category.
     *
     * If the doctor's profile has no speciality set, category is null and all
     * products are returned unfiltered.
     */
    @Transactional(readOnly = true)
    public FeedResponse getFeed(String category) {
        Optional<Speciality> speciality = Optional.empty();
        if(category != null){
             speciality  = specialityRepository.findByCode(category);
        }

        Pageable limitOnly   = PageRequest.of(0, FEED_LIMIT);
        Pageable newestFirst = PageRequest.of(0, FEED_LIMIT,
                Sort.by("createdAt").descending());

        List<Product> bestSellers = productSearchRepository
                .findBestSellers(ProductStatus.ACTIVE, speciality.isPresent() ?speciality.get().getId():null, limitOnly);

        List<Product> newArrivals = productSearchRepository
                .findNewArrivals(ProductStatus.ACTIVE, speciality.isPresent() ?speciality.get().getId():null, newestFirst);

        List<Product> flashSales = productSearchRepository
                .findFlashSales(ProductStatus.ACTIVE, speciality.isPresent() ?speciality.get().getId():null, newestFirst);

        return FeedResponse.builder()
                .bestSellers(toCards(bestSellers, FeedSection.BEST_SELLERS, true))
                .newArrivals(toCards(newArrivals, FeedSection.NEW_ARRIVALS, false))
                .flashSales(toCards(flashSales,   FeedSection.FLASH_SALES,  false))
                .build();
    }

    // =========================================================================
    // CATALOG SEARCH  —  GET /api/v1/catalog/products
    // =========================================================================

    /**
     * Full-text search with optional filters and pagination.
     *
     * Sort values (req.getSort()):
     *   price_asc    → cheapest unit price first
     *   price_desc   → most expensive first
     *   newest       → createdAt DESC (default)
     *   best_sellers → order count DESC (separate query)
     */
    @Transactional(readOnly = true)
    public Page<ProductFeedItemResponse> searchProducts(
            ProductSearchRequest req,
            Pageable             pageable
    ) {
        boolean isBestSellers = "best_sellers".equalsIgnoreCase(req.getSort());

        Page<Product> page;

        // Sort is baked into the query — pass an unsorted pageable
        Pageable unsorted = PageRequest.of(
                pageable.getPageNumber(), pageable.getPageSize());
        if (isBestSellers) {
            page = productSearchRepository.searchProductsByBestSellers(
                    ProductStatus.ACTIVE,
                    req.getQ(), req.getCategory(),
                    req.getMerchantId(),
                    req.getBrandName(),
                    req.getUnit(),
                    req.getMinPrice(), req.getMaxPrice(),
                    req.getInstallment(), req.getDiscountOnly(),
                    unsorted);
        } else {
            page = productSearchRepository.searchProducts(
                    ProductStatus.ACTIVE.name(),
                    req.getQ(),
                    req.getCategory(),
                    req.getMerchantId(),
                    req.getBrandName(),
                    req.getUnit(),
                    req.getMinPrice(),
                    req.getMaxPrice(),
                    req.getInstallment(),
                    req.getDiscountOnly(),
                    req.getSort(),
                    unsorted);
        }

        return page.map(p -> feedMapper.toFeedItem(
                p, null,
                productSearchRepository.countOrdersByProduct(p)));
    }

    // =========================================================================
    // INSTALLMENT PREVIEW  —  GET /api/v1/catalog/products/{id}/installment-preview
    // =========================================================================

//    @Transactional(readOnly = true)
//    public InstallmentPreviewResponse getInstallmentPreview(
//            UUID     productId,
//            int      qty,
//            UnitType unitType,
//            int      months
//    ) {
//        Product product = productSearchRepository.findById(productId)
//                .orElseThrow(() -> new DocStoreException(
//                        HttpStatus.NOT_FOUND,
//                        ApiErrorCodes.PRODUCT_NOT_FOUND,
//                        "Product not found."));
//
//        ProductInstallmentConfig config = product.getInstallmentConfig();
//
//        if (config == null || !config.isAvailable()) {
//            throw new DocStoreException(
//                    HttpStatus.UNPROCESSABLE_ENTITY,
//                    ApiErrorCodes.INSTALLMENT_NOT_ELIGIBLE,
//                    "This product does not support installment payments.");
//        }
//
//        if (months > config.getMaxMonths()) {
//            throw new DocStoreException(
//                    HttpStatus.UNPROCESSABLE_ENTITY,
//                    "MONTHS_EXCEED_MAX",
//                    "Requested months (" + months + ") exceed the maximum allowed ("
//                            + config.getMaxMonths() + ").");
//        }
//
//        ProductUnit unit = productUnitRepository
//                .findByProductIdAndUnitType(productId, unitType)
//                .orElseGet(() -> product.getUnits().stream()
//                        .min(Comparator.comparing(ProductUnit::getPrice))
//                        .orElseThrow(() -> new DocStoreException(
//                                HttpStatus.UNPROCESSABLE_ENTITY,
//                                ApiErrorCodes.NO_UNITS,
//                                "Product has no purchasable units.")));
//
//        BigDecimal effectiveUnitPrice = unit.getDiscountPrice() != null
//                ? unit.getDiscountPrice() : unit.getPrice();
//
//        BigDecimal baseCashPrice = effectiveUnitPrice.multiply(BigDecimal.valueOf(qty));
//
//        InstallmentType installmentType = resolveInstallmentType(product);
//        BigDecimal commissionRate = installmentType == InstallmentType.MONTHES_36
//                ? TWENTY_PCT_RATE : EIGHT_PCT_RATE;
//
//        BigDecimal commissionAmount    = baseCashPrice.multiply(commissionRate)
//                .setScale(0, RoundingMode.HALF_UP);
//        BigDecimal totalWithCommission = baseCashPrice.add(commissionAmount);
//        BigDecimal monthlyDeduction    = totalWithCommission
//                .divide(BigDecimal.valueOf(months), 0, RoundingMode.CEILING);
//
//        return InstallmentPreviewResponse.builder()
//                .productId(productId)
//                .unitType(unit.getUnitType())
//                .qty(qty)
//                .months(months)
//                .installmentType(installmentType)
//                .baseCashPrice(baseCashPrice)
//                .commissionAmount(commissionAmount)
//                .totalAmountWithCommission(totalWithCommission)
//                .monthlyDeduction(monthlyDeduction)
//                .commissionNote("سيتم الاستقطاع الشهري من راتبك في مصرف الرافدين")
//                .build();
//    }

    // =========================================================================
    // PRIVATE HELPERS
    // =========================================================================

    /**
     * Resolves the doctor's category preference from their UserProfile → Speciality.tag.
     * Speciality.tag must match the string values stored in Product.category.
     * Returns null if the doctor has no speciality set → feed is unfiltered.
     */
    private String resolveCategoryFromProfile(UUID doctorId) {
        return userProfileRepository.findById(doctorId)
                .map(UserProfile::getSpeciality)
                .map(s -> s != null ? s.getCode() : null)
                .orElse(null);
    }

    private List<ProductFeedItemResponse> toCards(
            List<Product> products,
            FeedSection   section,
            boolean       includeOrderCount
    ) {
        return products.stream()
                .map(p -> feedMapper.toFeedItem(
                        p,
                        section,
                        includeOrderCount
                                ? productSearchRepository.countOrdersByProduct(p)
                                : 0L))
                .toList();
    }

    private Pageable applySortToPageable(String sort, Pageable original) {
        Sort springSort = switch (sort == null ? "" : sort.toLowerCase()) {
            case "price_asc"  -> Sort.by("units.price").ascending();
            case "price_desc" -> Sort.by("units.price").descending();
            case "newest"     -> Sort.by("created_at").descending();
            default           -> Sort.by("created_at").descending();
        };
        return PageRequest.of(original.getPageNumber(), original.getPageSize(), springSort);
    }

//    private InstallmentType resolveInstallmentType(Product product) {
//        if (product.getMerchant() == null
//                || product.getMerchant().getInstallmentType() == null) {
//            return InstallmentType.FINANCED;
//        }
//        return product.getMerchant().getInstallmentType();
//    }
}