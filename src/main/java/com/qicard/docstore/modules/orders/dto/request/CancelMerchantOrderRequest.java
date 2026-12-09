package com.qicard.docstore.modules.orders.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Merchant request to cancel all of his items in an order")
public class CancelMerchantOrderRequest {

    @NotBlank(message = "Cancellation reason is required")
    @Size(max = 500, message = "Cancellation reason must be at most 500 characters")
    @Schema(description = "Why the merchant is cancelling the order", example = "Out of stock",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String reason;
}
