package com.qicard.docstore.modules.catalog.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data

@Schema(description = "Pricing and stock details for one unit type (PIECE or BOX)")
public class UpdateProductUnitRequest {

    @DecimalMin(value = "0.01", message = ValidationMessageKeys.MIN_VALUE)
    @Schema(description = "Unit price in IQD", example = "25000.00")
    private BigDecimal price;

    @Min(value = 0, message = ValidationMessageKeys.MIN_VALUE)
    @Schema(description = "Initial stock quantity", example = "100")
    private Integer quantityInStock;

    @Schema(description = "Optional internal SKU — must be unique across all products",
            example = "SKU-DN-001")
    private String sku;

    @Valid
    @Schema(description = "Wholesale bulk discount tiers for this unit")
    private List<DiscountTierDTO> discountTiers;


    private BigDecimal discountPrice;

    private Integer piecesPerBox;

    @DecimalMin(value = "0.01", message = ValidationMessageKeys.MIN_VALUE)
    @Schema(description = "Merchant-entered total price for this unit when bought via the " +
            "Non-Financed Installment plan — independent of `price`, no markup is added by the " +
            "system.", example = "1200.00")
    private BigDecimal installmentPrice;
}