package com.qicard.docstore.modules.orders.dto.response;

import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Builder;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Represents a single line item inside the cart response.
 */
@Schema(description = "A single product line item in the cart")
public record CartItemResponse(

        @Schema(description = "Cart item ID", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
        UUID cartItemId,

        @Schema(description = "Product unit ID", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
        UUID productUnitId,

        @Schema(description = "Product ID this unit belongs to", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
        UUID productId,

        @Schema(description = "Product nameEn in Arabic", example = "جهاز سونار")
        String nameAr,

        @Schema(description = "Product nameEn in English", example = "Ultrasound Device")
        String nameEn,

        @Schema(description = "Unit type: PIECE or BOX", example = "PIECE")
        String unitType,

        @Schema(description = "Quantity in the cart", example = "5")
        int qty,

        @Schema(description = "Price per unit locked at the time of adding to cart (IQD)", example = "150000.000")
        BigDecimal snapshotPrice,

        @Schema(description = "Current live price per unit (IQD) — may differ from snapshotPrice", example = "155000.000")
        BigDecimal currentPrice,

        @Schema(description = "Line total = snapshotPrice × qty (IQD)", example = "750000.000")
        BigDecimal lineTotal,

        @Schema(description = "Optional doctor note for this item", example = "Pack individually")
        String buyerNote,

        @Schema(description = "Available stock for this unit", example = "20")
        int availableStock,

        PaymentType paymentType,

        InstallmentType installmentType,

        BigDecimal installmentPrice,

        Integer installmentMonths

) {}
