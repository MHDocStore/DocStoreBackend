package com.qicard.docstore.modules.users.dto.request;

import com.qicard.docstore.modules.users.enums.MerchantEditRequestStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "Request body to approve or reject a merchant's pending profile edit")
public class ReviewMerchantEditRequestRequest {

    @NotNull
    @Schema(description = "Must be APPROVED or REJECTED", example = "APPROVED")
    private MerchantEditRequestStatus status;

    @Schema(description = "Optional note explaining the decision (e.g. reason for rejection)",
            example = "Store description contains a phone number, which isn't allowed there")
    private String reviewNote;
}
