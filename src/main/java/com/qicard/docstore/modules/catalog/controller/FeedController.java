package com.qicard.docstore.modules.catalog.controller;

import com.qicard.docstore.modules.catalog.dto.request.ProductSearchRequest;
import com.qicard.docstore.modules.catalog.dto.response.FeedResponse;
import com.qicard.docstore.modules.catalog.dto.response.InstallmentPreviewResponse;
import com.qicard.docstore.modules.catalog.dto.response.ProductFeedItemResponse;
import com.qicard.docstore.modules.catalog.enums.UnitType;
import com.qicard.docstore.modules.catalog.service.FeedService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Catalog browsing endpoints — accessible by authenticated DOCTOR / PHARMACIST.
 *
 * Base path: /api/v1/catalog
 *
 * NOTE on @AuthenticationPrincipal:
 *   This controller expects the Spring Security principal to be the user's UUID.
 *   In your JwtFilter (security module), after validating the JWT, set:
 *
 *     UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
 *         UUID.fromString(claims.getSubject()),   // ← principal = UUID
 *         null,
 *         authorities
 *     );
 *
 *   If your filter currently sets a UserDetails object as the principal, change
 *   the parameter to @AuthenticationPrincipal UserDetails ud and extract the
 *   UUID with UUID.fromString(ud.getUsername()).
 */
@RestController
@RequestMapping("/api/v1/catalog")
@RequiredArgsConstructor
@Tag(name = "Catalog — Feed & Search",
     description = "Product discovery endpoints for the doctor mobile app")
public class FeedController {

    private final FeedService feedService;

    // =========================================================================
    // HOME FEED
    // =========================================================================

    /**
     * GET /api/v1/catalog/feed
     *
     * Returns three horizontal-scroll carousels for the home screen:
     *   bestSellers  — top 10 by confirmed order count, filtered to the doctor's speciality
     *   newArrivals  — 10 most recently added products
     *   flashSales   — up to 10 products with an active discount price
     */
    @GetMapping("/feed")
    @Operation(
        summary = "Get personalised home feed",
        description = "Returns bestSellers, newArrivals, and flashSales sections. " +
                      "Each section is filtered to the authenticated doctor's medical speciality. " +
                      "If the doctor has not yet set a speciality the feed is unfiltered."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Feed returned"),
        @ApiResponse(responseCode = "401", description = "Not authenticated")
    })
    public ResponseEntity<FeedResponse> getFeed(
//            @AuthenticationPrincipal UUID doctorId
            @RequestParam String category
    ) {
        return ResponseEntity.ok(feedService.getFeed(category));
    }

    // =========================================================================
    // CATALOG SEARCH
    // =========================================================================

    /**
     * GET /api/v1/catalog/products
     *
     * Full-text + filter search with pagination.
     * All query parameters are optional.
     * Default page size: 20.
     *
     * Sort options (?sort=):
     *   price_asc | price_desc | newest (default) | best_sellers
     */
    @GetMapping("/products")
    @Operation(
        summary = "Search and filter products",
        description = "Full-text search (Arabic / English) combined with optional filters. " +
                      "Returns paginated ACTIVE products."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Products returned"),
        @ApiResponse(responseCode = "401", description = "Not authenticated")
    })
    public ResponseEntity<Page<ProductFeedItemResponse>> searchProducts(

            @Parameter(description = "Full-text search term (nameEn, description, company)")
            @RequestParam(required = false) String q,

            @Parameter(description = "Medical category filter")
            @RequestParam(required = false) String category,

            @Parameter(description = "Merchant UUID filter")
            @RequestParam(required = false) String merchantId,

            @Parameter(description = "Speciality tag filter")
            @RequestParam(required = false) String speciality,

            @Parameter(description = "Unit type filter: PIECE or BOX")
            @RequestParam(required = false) String unit,

            @Parameter(description = "Minimum price in IQD (inclusive)")
            @RequestParam(required = false) BigDecimal minPrice,

            @Parameter(description = "Maximum price in IQD (inclusive)")
            @RequestParam(required = false) BigDecimal maxPrice,

            @Parameter(description = "true = installment-eligible products only")
            @RequestParam(required = false) Boolean installment,

            @Parameter(description = "true = discounted products only")
            @RequestParam(required = false) Boolean discountOnly,

            @Parameter(description = "Company / brand nameEn filter (partial match)")
            @RequestParam(required = false) String brandName,

            @Parameter(description = "Sort: price_asc | price_desc | newest | best_sellers")
            @RequestParam(required = false) String sort,

            @PageableDefault(size = 20) Pageable pageable
    ) {
        ProductSearchRequest req = new ProductSearchRequest();
        req.setQ(q);
        req.setCategory(category);
        req.setMerchantId(merchantId);
        req.setUnit(unit);
        req.setMinPrice(minPrice);
        req.setMaxPrice(maxPrice);
        req.setInstallment(installment);
        req.setDiscountOnly(discountOnly);
        req.setBrandName(brandName);
        req.setSort(sort);

        return ResponseEntity.ok(feedService.searchProducts(req, pageable));
    }

//    // =========================================================================
//    // INSTALLMENT PREVIEW
//    // =========================================================================
//
//    /**
//     * GET /api/v1/catalog/products/{productId}/installment-preview
//     *
//     * Calculates the monthly installment breakdown for a specific product,
//     * quantity, unit type, and number of months.
//     *
//     * Shown in the interactive calculator on the product detail screen
//     * before the doctor adds the item to the cart.
//     *
//     * Example:
//     *   GET /api/v1/catalog/products/{id}/installment-preview?qty=5&unitType=PIECE&months=18
//     */
//    @GetMapping("/products/{productId}/installment-preview")
//    @PreAuthorize("hasAnyRole('DOCTOR', 'ADMIN')")
//    @Operation(
//        summary = "Get installment payment preview",
//        description = "Returns the full monthly payment breakdown. " +
//                      "The commission rate (8% or 20%) is derived from the merchant's settlement plan."
//    )
//    @ApiResponses({
//        @ApiResponse(responseCode = "200", description = "Preview calculated"),
//        @ApiResponse(responseCode = "404", description = "Product not found"),
//        @ApiResponse(responseCode = "422", description = "Installments not available for this product, " +
//                                                          "or months exceed the configured maximum")
//    })
//    public ResponseEntity<InstallmentPreviewResponse> getInstallmentPreview(
//
//            @Parameter(description = "Product UUID", required = true)
//            @PathVariable UUID productId,
//
//            @Parameter(description = "Quantity to calculate for", example = "1")
//            @RequestParam(defaultValue = "1") int qty,
//
//            @Parameter(description = "Unit type: PIECE or BOX", example = "PIECE")
//            @RequestParam(defaultValue = "PIECE") UnitType unitType,
//
//            @Parameter(description = "Number of installment months", example = "18")
//            @RequestParam(defaultValue = "12") int months
//    ) {
//        return ResponseEntity.ok(
//                feedService.getInstallmentPreview(productId, qty, unitType, months));
//    }
}
