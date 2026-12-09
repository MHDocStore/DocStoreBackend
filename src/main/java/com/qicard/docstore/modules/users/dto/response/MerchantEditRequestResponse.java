package com.qicard.docstore.modules.users.dto.response;

import com.qicard.docstore.modules.users.enums.MerchantEditRequestStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@Schema(description = "A merchant's self-service profile edit, staged for admin review")
public class MerchantEditRequestResponse {

    private UUID id;

    private UUID merchantId;

    @Schema(description = "Requested field changes — same shape as the update request body, only changed keys present")
    private Map<String, Object> changes;

    private MerchantEditRequestStatus status;

    private UUID submittedById;

    private OffsetDateTime submittedAt;

    private UUID reviewedById;

    private String reviewNote;

    private OffsetDateTime reviewedAt;
}
