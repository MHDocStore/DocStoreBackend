package com.qicard.docstore.modules.orders.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

/**
 * Describes a cart item that has insufficient stock at validation time.
 * The frontend must remove or reduce these items before checkout can proceed.
 */
@Schema(description = "Cart item with insufficient stock detected during pre-checkout validation")
public record OutOfStockItemDto(

        @Schema(description = "Cart item ID", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
        UUID cartItemId,

        @Schema(description = "Product unit ID", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
        UUID productUnitId,

        @Schema(description = "Product nameEn in Arabic", example = "قفازات طبية")
        String nameAr,

        @Schema(description = "Product nameEn in English", example = "Medical Gloves")
        String nameEn,

        @Schema(description = "Quantity the doctor has in the cart", example = "50")
        int requestedQty,

        @Schema(description = "Actual available stock right now", example = "10")
        int availableStock
) {}
