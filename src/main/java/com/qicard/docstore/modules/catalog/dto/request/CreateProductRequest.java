package com.qicard.docstore.modules.catalog.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "Request body to create a new product in a merchant's catalog")
public class CreateProductRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String nameEn;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String nameAr;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String descriptionEn;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String descriptionAr;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Medical category", example = "DENTAL")
    private String category;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Id of the existing brand")
    private String brandId;

    @NotEmpty(message = ValidationMessageKeys.REQUIRED)
    @Valid
    @Schema(description = "At least one unit (PIECE or BOX) must be provided")
    private List<ProductUnitDTO> units;

    @Valid
    @Schema(description = "Installment config — omit to disable installments on this product")
    private InstallmentConfigDTO installmentConfig;

    @Valid
    @Schema(description = "Product images — upload to Firebase first, then pass the URLs here")
    private List<String> imagesUrls;

    @Valid
    private String countryOfOrigin;

    @Min(value = 1, message = ValidationMessageKeys.MIN_VALUE)
    private Integer productLowStockThreshold;


}
