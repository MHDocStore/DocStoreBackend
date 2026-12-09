package com.qicard.docstore.modules.orders.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to create a new order from cart")
public class CreateOrderRequest {

    @NotNull(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Delivery address ID", required = true, example = "123e4567-e89b-12d3-a456-426614174000")
    private UUID addressId;

    @NotNull(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Payment method", required = true, allowableValues = {"CARD", "CASH_ON_DELIVERY", "BANK_TRANSFER"})
    private PaymentType paymentType;

    @Schema(description = "Idempotency key for exactly-once processing", example = "req_abc123def456")
    private String idempotencyKey;

    @Schema(description = "Optional order notes", example = "Please call before delivery")
    private String note;
}