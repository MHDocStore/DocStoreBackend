package com.qicard.docstore.modules.orders.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Groups cart items by merchant for display and future order-splitting logic.
 * At checkout, each merchant group becomes a separate sub-order.
 */
@Schema(description = "Cart items grouped by merchant")
public record CartMerchantGroupResponse(

        @Schema(description = "Merchant ID", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
        UUID merchantId,

        @Schema(description = "Merchant store nameEn", example = "مستلزمات الأسنان الألمانية")
        String storeName,

        @Schema(description = "Items belonging to this merchant in the cart")
        List<CartItemResponse> items,

        @Schema(description = "Subtotal for this merchant's items (snapshotPrice × qty, IQD)", example = "1250000.000")
        BigDecimal subtotal
) {}
