package com.qicard.docstore.modules.catalog.dto.request;

import com.qicard.docstore.modules.catalog.enums.UnitType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * Query parameters for GET /api/v1/catalog/products
 * All fields are optional — a null field means that filter is skipped entirely.
 */
@Data
@Schema(description = "Filter and search parameters for the product catalog")
public class ProductSearchRequest {

    @Schema(
            description = "Free-text search term. Matched against product nameEn and brand nameEn (case-insensitive).",
            example = "سونار"
    )
    private String q;

    @Schema(
            description = "Filter by category (exact match on Product.category).",
            example = "dental"
    )
    private String category;

    @Schema(
            description = "Filter by merchant UUID (exact match on Product.merchant.id).",
            example = "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
    )
    private String merchantId;

    @Schema(
            description = "Filter by brand nameEn — partial case-insensitive match on Brand.nameEn. " +
                    "Use this for free-text brand filtering.",
            example = "Philips"
    )
    private String brandName;

    @Schema(description = "Filter by unit type: PIECE or BOX.")
    private String unit;

    @Schema(description = "Minimum cash price inclusive (IQD).", example = "50000")
    private BigDecimal minPrice;

    @Schema(description = "Maximum cash price inclusive (IQD).", example = "500000")
    private BigDecimal maxPrice;

    @Schema(description = "true = only products where installment payment is available.")
    private Boolean installment;

    @Schema(description = "true = only products with a discount_price on at least one unit.")
    private Boolean discountOnly;

    @Schema(
            description = "Sort order: price_asc | price_desc | newest | best_sellers",
            example = "newest",
            allowableValues = {"price_asc", "price_desc", "newest", "best_sellers"}
    )
    private String sort;
}