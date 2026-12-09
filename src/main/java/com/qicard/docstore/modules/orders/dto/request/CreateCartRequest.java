package com.qicard.docstore.modules.orders.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * Request body for adding a product unit to the cart.
 */
@Schema(description = "Request to add a product unit to the active cart")
public record CreateCartRequest(

        @NotNull(message = ValidationMessageKeys.REQUIRED)
        List<AddCartItemRequest> cartItems
) {}
