package com.qicard.docstore.modules.catalog.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
@Schema(description = "Request body to update an existing product. All fields optional.")
public class UpdateProductRequest {

    private String nameEn;

    private String nameAr;

    private String descriptionEn;

    private String descriptionAr;

    @Schema(description = "Updated medical category", example = "DENTAL")
    private String category;

    @Schema(description = "Id of the existing brand")
    private String brandId;

    @Valid
    @Schema(description = "Updated installment configuration")
    private InstallmentConfigDTO installmentConfig;

    @Valid
    @Schema(description = "Product images — upload to Firebase first, then pass the URLs here")
    private List<String> imagesUrls;

    @Valid
    private String countryOfOrigin;

    @Min(value = 1, message = ValidationMessageKeys.MIN_VALUE)
    private Integer productLowStockThreshold;

}