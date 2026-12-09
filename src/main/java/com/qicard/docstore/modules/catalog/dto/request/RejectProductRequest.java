package com.qicard.docstore.modules.catalog.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Optional body when rejecting a product review")
public class RejectProductRequest {

    @Schema(description = "Optional note explaining why the product was rejected",
            example = "Product images are blurry, please re-upload")
    private String reviewNote;
}
