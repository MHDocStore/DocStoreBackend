package com.qicard.docstore.modules.catalog.controller;

import com.qicard.docstore.modules.catalog.dto.request.*;
import com.qicard.docstore.modules.catalog.dto.response.*;
import com.qicard.docstore.modules.catalog.enums.ProductStatus;
import com.qicard.docstore.modules.catalog.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Products", description = "Product catalog management")
public class ProductController {

    private final ProductService productService;

    // ══════════════════════════════════════════════════════════════════════════
    // MERCHANT — own products  (/api/v1/merchant/products/...)
    // ══════════════════════════════════════════════════════════════════════════

    @PostMapping("/api/v1/merchant/products/create")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MERCHANT')")
    @Operation(
            summary     = "Create a product (Merchant)",
            description = "Merchant creates a product in their own catalog. " +
                    "Product starts as DRAFT — call POST .../submit to request review.",
            responses   = {
                    @ApiResponse(responseCode = "201", description = "Product created as DRAFT"),
                    @ApiResponse(responseCode = "409", description = "SKU already in use"),
                    @ApiResponse(responseCode = "403", description = "Caller is not a MERCHANT")
            }
    )
    public ProductResponse createAsMerchant(
            @Valid @RequestBody CreateProductRequest request,
            @AuthenticationPrincipal DocStorePrincipal principal
    ) {
        return productService.create(principal.merchantId(), request);
    }

    @GetMapping("/api/v1/merchant/products")
    @PreAuthorize("hasRole('MERCHANT')")
    @Operation(
            summary     = "List own products (Merchant)",
            description = "Paginated list of this merchant's products. " +
                    "Filter by status or category. ?page=0&size=20&sort=createdAt,desc",
            responses   = @ApiResponse(responseCode = "200", description = "Page of product summaries")
    )
    public Page<ProductResponse> listAsMerchant(
            @RequestParam(required = false) ProductStatus status,
            @RequestParam(required = false) String category,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable,
            @AuthenticationPrincipal DocStorePrincipal principal
    ) {
        return productService.getAll(principal.merchantId(), status, category, pageable);
    }



    @GetMapping("/api/v1/merchant/products/{productId}")
    @PreAuthorize("hasRole('MERCHANT') and @productSecurity.isOwner(authentication, #productId)")
    @Operation(
            summary   = "Get own product by ID (Merchant)",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Product found"),
                    @ApiResponse(responseCode = "404", description = "Product not found"),
                    @ApiResponse(responseCode = "403", description = "Not your product")
            }
    )
    public ProductResponse getByIdAsMerchant(
            @PathVariable UUID productId
    ) {
        return productService.getById(productId);
    }

    @PutMapping("/api/v1/merchant/products/{productId}")
    @PreAuthorize("hasRole('MERCHANT') and @productSecurity.isOwner(authentication, #productId)")
    @Operation(
            summary     = "Update product core fields (Merchant)",
            description = "Updates nameEn, description, category, and/or installment config. " +
                    "Units and tiers have dedicated sub-resource endpoints.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Product updated"),
                    @ApiResponse(responseCode = "404", description = "Product not found"),
                    @ApiResponse(responseCode = "403", description = "Not your product")
            }
    )
    public ProductResponse updateAsMerchant(
            @PathVariable UUID productId,
            @Valid @RequestBody UpdateProductRequest request
    ) {
        return productService.update(productId, request);
    }

    @PostMapping("/api/v1/merchant/products/{productId}/submit")
    @PreAuthorize("hasRole('MERCHANT') and @productSecurity.isOwner(authentication, #productId)")
    @Operation(
            summary     = "Submit product for admin review (Merchant)",
            description = "Transitions product from DRAFT → PENDING_REVIEW. " +
                    "Product must have at least one unit before submitting.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Product submitted for review"),
                    @ApiResponse(responseCode = "422", description = "Product is not in DRAFT status or has no units")
            }
    )
    public ProductResponse submitForReview(@PathVariable UUID productId) {
        return productService.submitForReview(productId);
    }

    @DeleteMapping("/api/v1/products/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('MERCHANT') and @productSecurity.isOwner(authentication, #productId)")
    @Operation(
            summary     = "Soft-delete a product (Merchant)",
            description = "Sets deletedAt — product disappears from all queries via @SQLRestriction.",
            responses   = {
                    @ApiResponse(responseCode = "204", description = "Product deleted"),
                    @ApiResponse(responseCode = "403", description = "Not your product")
            }
    )
    public void deleteProduct(@PathVariable UUID productId) {
        productService.deleteProduct(productId);
    }

    // ── Units (Merchant) ──────────────────────────────────────


    @PostMapping("/api/v1/merchant/products/{productId}/units/add")
    @PreAuthorize("hasRole('MERCHANT') and @productSecurity.isOwner(authentication, #productId)")
    public ProductResponse addUnit(
            @PathVariable UUID productId,
            @Valid @RequestBody ProductUnitDTO request
    ) {
        return productService.addUnit(productId, request);
    }

    @PutMapping("/api/v1/merchant/products/{productId}/units/{unitId}")
    @PreAuthorize("hasRole('MERCHANT') and @productSecurity.isOwner(authentication, #productId)")
    @Operation(
            summary     = "Update a product unit (Merchant)",
            description = "Updates price, stock quantity, or SKU for a specific unit.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Unit updated"),
                    @ApiResponse(responseCode = "404", description = "Unit not found for this product"),
                    @ApiResponse(responseCode = "409", description = "SKU already in use")
            }
    )
    public ProductResponse updateUnit(
            @PathVariable UUID productId,
            @PathVariable UUID unitId,
            @Valid @RequestBody UpdateProductUnitRequest request
    ) {
        return productService.updateUnit(productId, unitId, request);
    }

    @DeleteMapping("/api/v1/merchant/products/{productId}/units/{unitId}")
    @PreAuthorize("hasRole('MERCHANT') and @productSecurity.isOwner(authentication, #productId)")
    @Operation(
            summary     = "Delete a product unit (Merchant)",
            description = "Removes a specific unit from the product. The product must have at least one unit remaining.",
            responses   = {
                    @ApiResponse(responseCode = "204", description = "Unit deleted successfully"),
                    @ApiResponse(responseCode = "400", description = "Cannot delete the last unit of a product"),
                    @ApiResponse(responseCode = "404", description = "Unit not found for this product")
            }
    )
    public void deleteUnit(
            @PathVariable UUID productId,
            @PathVariable UUID unitId
    ) {
        productService.deleteUnit(productId, unitId);
    }

    // ── Discount tiers (Merchant) ─────────────────────────────

    @PostMapping("/api/v1/merchant/products/{productId}/units/{unitId}/tiers/add")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MERCHANT') and @productSecurity.isOwner(authentication, #productId)")
    @Operation(
            summary     = "Add a discount tier to a unit (Merchant)",
            description = "Adds a wholesale bulk discount tier. " +
                    "When a buyer orders >= minQty, discountPct is applied to the unit price.",
            responses   = {
                    @ApiResponse(responseCode = "201", description = "Tier added"),
                    @ApiResponse(responseCode = "404", description = "Unit not found")
            }
    )
    public ProductResponse addDiscountTier(
            @PathVariable UUID productId,
            @PathVariable UUID unitId,
            @Valid @RequestBody DiscountTierDTO request
    ) {
        return productService.addDiscountTier(productId, unitId, request);
    }

    @PutMapping("/api/v1/merchant/products/{productId}/units/{unitId}/tiers/{tierId}")
    @PreAuthorize("hasRole('MERCHANT') and @productSecurity.isOwner(authentication, #productId)")
    @Operation(
            summary   = "Update a discount tier (Merchant)",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Tier updated"),
                    @ApiResponse(responseCode = "404", description = "Tier not found")
            }
    )
    public ProductResponse updateDiscountTier(
            @PathVariable UUID productId,
            @PathVariable UUID unitId,
            @PathVariable UUID tierId,
            @Valid @RequestBody DiscountTierDTO request
    ) {
        return productService.updateDiscountTier(productId, unitId, tierId, request);
    }

    @DeleteMapping("/api/v1/merchant/products/{productId}/units/{unitId}/tiers/{tierId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('MERCHANT') and @productSecurity.isOwner(authentication, #productId)")
    @Operation(
            summary   = "Delete a discount tier (Merchant)",
            responses = {
                    @ApiResponse(responseCode = "204", description = "Tier deleted"),
                    @ApiResponse(responseCode = "404", description = "Tier not found")
            }
    )
    public void deleteDiscountTier(
            @PathVariable UUID productId,
            @PathVariable UUID unitId,
            @PathVariable UUID tierId
    ) {
        productService.deleteDiscountTier(productId, unitId, tierId);
    }

    // ══════════════════════════════════════════════════════════════════════════
    // SALES REP — on behalf of assigned merchant (/api/v1/sales/merchants/..)
    // ══════════════════════════════════════════════════════════════════════════

    @PostMapping("/api/v1/sales/merchants/{merchantId}/products")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SALES_REP', 'ADMIN')")
    @Operation(
            summary     = "Create a product on behalf of a merchant (Sales Rep)",
            description = "Sales rep or Admin adds a product to a merchant's catalog. " +
                    "Typically used during initial onboarding to help the merchant set up.",
            responses   = {
                    @ApiResponse(responseCode = "201", description = "Product created as DRAFT"),
                    @ApiResponse(responseCode = "404", description = "Merchant not found"),
                    @ApiResponse(responseCode = "409", description = "SKU already in use")
            }
    )
    public ProductResponse createOnBehalf(
            @Parameter(description = "Target merchant UUID") @PathVariable UUID merchantId,
            @Valid @RequestBody CreateProductRequest request
    ) {
        return productService.create(merchantId, request);
    }

    @GetMapping("/api/v1/sales/merchants/{merchantId}/products")
    @PreAuthorize("hasAnyRole('SALES_REP', 'ADMIN')")
    @Operation(
            summary   = "List a merchant's products (Sales Rep)",
            responses = @ApiResponse(responseCode = "200", description = "Page of product summaries")
    )
    public Page<ProductResponse> listOnBehalf(
            @PathVariable UUID merchantId,
            @RequestParam(required = false) ProductStatus status,
            @RequestParam(required = false) String category,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable
    ) {
        return productService.getAll(merchantId, status, category, pageable);
    }

    @PutMapping("/api/v1/sales/merchants/{merchantId}/products/{productId}")
    @PreAuthorize("hasAnyRole('SALES_REP', 'ADMIN')")
    @Operation(
            summary   = "Update a product on behalf of a merchant (Sales Rep)",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Product updated"),
                    @ApiResponse(responseCode = "404", description = "Product not found")
            }
    )
    public ProductResponse updateOnBehalf(
            @PathVariable UUID merchantId,
            @PathVariable UUID productId,
            @Valid @RequestBody UpdateProductRequest request
    ) {
        return productService.update(productId, request);
    }

    // ══════════════════════════════════════════════════════════════════════════
    // ADMIN / SUPPORT — review queue (/api/v1/admin/products/...)
    // ══════════════════════════════════════════════════════════════════════════

    @GetMapping("/api/v1/admin/products")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(
            summary     = "List all products across all merchants (Admin/Support)",
            description = "Full admin view. Filter by merchantId, status, or category.",
            responses   = @ApiResponse(responseCode = "200", description = "Page of product summaries")
    )
    public Page<ProductResponse> listAll(
            @RequestParam(required = false) UUID          merchantId,
            @RequestParam(required = false) ProductStatus status,
            @RequestParam(required = false) String        category,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable
    ) {
        return productService.getAll(merchantId, status, category, pageable);
    }


    @PostMapping("/api/v1/admin/products/{productId}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(
            summary     = "Approve a product (Admin/Support)",
            description = "Transitions product from PENDING_REVIEW → ACTIVE. " +
                    "Product becomes visible to doctors in the catalog.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Product is now ACTIVE"),
                    @ApiResponse(responseCode = "422", description = "Product is not in PENDING_REVIEW status")
            }
    )
    public ProductResponse approve(
            @PathVariable UUID productId,
            @AuthenticationPrincipal DocStorePrincipal principal
    ) {
        return productService.approve(productId, principal.userId());
    }

    @PostMapping("/api/v1/admin/products/{productId}/reject")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(
            summary     = "Reject a product review (Admin/Support)",
            description = "Transitions product from PENDING_REVIEW → REJECTED. Stays hidden from " +
                    "doctors; the merchant can edit and re-submit, which re-enters the review queue.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Product marked REJECTED"),
                    @ApiResponse(responseCode = "422", description = "Product is not in PENDING_REVIEW status")
            }
    )
    public ProductResponse reject(
            @PathVariable UUID productId,
            @RequestBody(required = false) RejectProductRequest request,
            @AuthenticationPrincipal DocStorePrincipal principal
    ) {
        String reviewNote = request != null ? request.getReviewNote() : null;
        return productService.reject(productId, principal.userId(), reviewNote);
    }

    @PostMapping("/api/v1/admin/products/{productId}/suspend")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(
            summary     = "Suspend a LIVE product (Admin/Support)",
            description = "Moves product to SUSPENDED — hidden from the catalog.",
            responses   = @ApiResponse(responseCode = "200", description = "Product suspended")
    )
    public ProductResponse suspend(@PathVariable UUID productId) {
        return productService.suspend(productId);
    }

    @PostMapping("/api/v1/admin/products/{productId}/unsuspend")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(
            summary     = "Unsuspend a product (Admin/Support)",
            description = "Moves product from SUSPENDED → LIVE.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Product is LIVE again"),
                    @ApiResponse(responseCode = "422", description = "Product is not SUSPENDED")
            }
    )
    public ProductResponse unsuspend(@PathVariable UUID productId) {
        return productService.unsuspend(productId);
    }


    // ــــــــــــــــــــــــــــــــــــــــــــــــــــ DOCTOR
    @GetMapping("api/v1/allProducts")
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(
            summary = "List all ACTIVE products",
            description = "Only ever returns ACTIVE products — DRAFT, PENDING_REVIEW, REJECTED, " +
                    "INACTIVE and DELETED products never reach a doctor, same as the catalog feed.",
            responses = @ApiResponse(responseCode = "200", description = "Page of products")
    )
    public Page<ProductResponse> listAllProducts(
            @Parameter(description = "Filter by medical category", example = "DENTAL")
            @RequestParam(required = false) String category,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable
    ) {
        return productService.getAll(null, ProductStatus.ACTIVE, category, pageable);
    }

    @GetMapping("/api/v1/products/{productId}")
    @Operation(
            summary   = "Get any product by ID (Admin/Support/Doctor)",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Product found"),
                    @ApiResponse(responseCode = "404", description = "Product not found")
            }
    )
    public ProductResponse getById(@PathVariable UUID productId) {
        return productService.getById(productId);
    }
}
