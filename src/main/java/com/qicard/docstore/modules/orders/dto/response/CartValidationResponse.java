package com.qicard.docstore.modules.orders.dto.response;

import com.qicard.docstore.modules.orders.dto.OutOfStockItemDto;
import com.qicard.docstore.modules.orders.dto.PriceChangeDto;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Result of the pre-checkout cart validation.
 *
 * Rules:
 * - If valid = true  → the cart is clean, proceed to checkout immediately.
 * - If valid = false → the frontend must show the doctor what changed before allowing checkout.
 *   The doctor must explicitly confirm price changes.
 *   Out-of-stock items must be removed before checkout can be attempted again.
 */
@Schema(description = "Result of pre-checkout cart validation. If valid = false, the doctor must review and confirm before proceeding.")
public record CartValidationResponse(

        @Schema(description = "True if the cart is ready for checkout with no issues. False if action is required from the doctor.", example = "false")
        boolean valid,

        @Schema(description = "List of items whose price changed since they were added to cart")
        List<PriceChangeDto> priceChanges,

        @Schema(description = "List of items that no longer have sufficient stock")
        List<OutOfStockItemDto> outOfStockItems
) {}
