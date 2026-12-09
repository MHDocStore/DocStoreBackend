package com.qicard.docstore.modules.orders.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Full cart response returned to the doctor.
 * Items are grouped by merchant to reflect how the cart will be split at checkout.
 */
@Schema(description = "The doctor's full active cart, grouped by merchant")
public record CartResponse(

        @Schema(description = "Cart ID", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
        UUID cartId,

        @Schema(description = "Cart items grouped by merchant")
        List<CartMerchantGroupResponse> merchantGroups,

        @Schema(description = "Grand total across all merchants (IQD)", example = "2500000.000")
        BigDecimal grandTotal,

        @Schema(description = "Total number of distinct items in the cart", example = "4")
        int totalItemCount,

        @Schema(description = "When this cart expires. It is extended on each interaction.", example = "2026-05-16T10:30:00Z")
        Instant expiresAt
) {}
