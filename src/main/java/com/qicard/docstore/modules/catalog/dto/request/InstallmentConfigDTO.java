package com.qicard.docstore.modules.catalog.dto.request;

import com.qicard.docstore.modules.installments.enums.InstallmentType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Installment availability configuration for this product")
public class InstallmentConfigDTO {

    @Schema(description = "Whether installment payment is available", example = "true")
    private Boolean available;

    private InstallmentType type;
}