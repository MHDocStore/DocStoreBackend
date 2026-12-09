package com.qicard.docstore.modules.orders.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Request body for adding a product unit to the cart.
 */
@Schema(description = "Request to add a product unit to the active cart")
public record AddCartItemRequest(

        @Schema(description = "ID of the product unit (PIECE or BOX) to add", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
        @NotNull(message = ValidationMessageKeys.REQUIRED)
        UUID productUnitId,

        @NotNull(message = ValidationMessageKeys.REQUIRED)
        PaymentType paymentType,

        InstallmentType installmentType,

        BigDecimal installmentPrice,

        Integer installmentMonths,

        @Min(value = 1, message = ValidationMessageKeys.QTY_MIN)
        int qty,

        String buyerNote
) {}
