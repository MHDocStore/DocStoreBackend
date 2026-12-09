package com.qicard.docstore.modules.catalog.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Schema(description = "A wholesale discount tier — activates when buyer orders at least minQty units")
public class DiscountTierDTO {

    @Schema(description = "Tier id")
    private UUID tierId;

    @Min(value = 1, message = ValidationMessageKeys.MIN_VALUE)
    @NotNull(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Minimum quantity to activate this tier", example = "100")
    private Integer minQty;

    @NotNull(message = ValidationMessageKeys.REQUIRED)
    @DecimalMin(value = "0.01", message = ValidationMessageKeys.MIN_VALUE)
    @DecimalMax(value = "100.00", message = ValidationMessageKeys.MAX_VALUE)
    @Schema(description = "Discount percentage applied when tier is active (e.g. 10.00 = 10%)",
            example = "10.00")
    private BigDecimal discountPct;
}