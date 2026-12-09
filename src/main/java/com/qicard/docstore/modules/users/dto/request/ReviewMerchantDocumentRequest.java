package com.qicard.docstore.modules.users.dto.request;

import com.qicard.docstore.modules.users.enums.MerchantDocumentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "Request body to approve or reject a pending merchant document")
public class ReviewMerchantDocumentRequest {

    @NotNull
    @Schema(description = "Must be APPROVED or REJECTED", example = "APPROVED")
    private MerchantDocumentStatus status;

    @Schema(description = "Optional note explaining the decision (e.g. reason for rejection)",
            example = "License image is illegible, please re-upload")
    private String reviewNote;
}
