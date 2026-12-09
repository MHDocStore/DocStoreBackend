package com.qicard.docstore.modules.orders.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Describes a price change detected during cart validation.
 * The frontend should show this to the doctor and ask for confirmation
 * before proceeding to checkout.
 */
@Schema(description = "Price change detected for a cart item during pre-checkout validation")
public record PriceChangeDto(

        @Schema(description = "Cart item ID", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
        UUID cartItemId,

        @Schema(description = "Product unit ID", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
        UUID productUnitId,

        @Schema(description = "Product nameEn in Arabic", example = "جهاز سونار")
        String nameAr,

        @Schema(description = "Product nameEn in English", example = "Ultrasound Device")
        String nameEn,

        @Schema(description = "Price locked when item was added to cart (IQD)", example = "150000.000")
        BigDecimal oldPrice,

        @Schema(description = "Current live price (IQD)", example = "165000.000")
        BigDecimal newPrice,

        @Schema(description = "Quantity in cart", example = "5")
        int qty,

        @Schema(description = "Difference in line total (newPrice - oldPrice) × qty (IQD). Negative = price dropped.", example = "75000.000")
        BigDecimal lineTotalDifference
) {}
