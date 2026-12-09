package com.qicard.docstore.modules.orders.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;

/**
 * Request body for updating the quantity of an existing cart item.
 * Sending qty = 0 is equivalent to removing the item — handled by the service.
 */
@Schema(description = "Request to update the quantity of a cart item")
public record UpdateCartItemRequest(

        @Schema(description = "New quantity. Must be at least 1. To remove, call DELETE instead.", example = "10")
        @Min(value = 1, message = ValidationMessageKeys.QTY_MIN)
        int qty,

        @Schema(description = "Updated buyer note for this item (optional, replaces the existing note)", example = "Urgent, please prioritize")
        String buyerNote
) {}
