package com.qicard.docstore.modules.users.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "Request body to attach a document link to a merchant")
public class CreateMerchantDocumentRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Document storage link (e.g. Firebase Storage CDN URL)",
            example = "https://storage.googleapis.com/docstore/merchants/123/license.pdf")
    private String docLink;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Display name of the document", example = "Business License")
    private String docName;
}
