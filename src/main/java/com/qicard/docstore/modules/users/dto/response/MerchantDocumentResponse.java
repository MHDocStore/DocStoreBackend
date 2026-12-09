package com.qicard.docstore.modules.users.dto.response;

import com.qicard.docstore.modules.users.enums.MerchantDocumentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@Schema(description = "A single merchant document link")
public class MerchantDocumentResponse {

    @Schema(description = "Document record UUID")
    private UUID id;

    @Schema(description = "Merchant UUID this document belongs to")
    private UUID merchantId;

    @Schema(description = "Document storage link (e.g. Firebase Storage CDN URL)")
    private String docLink;

    @Schema(description = "Display name of the document")
    private String docName;

    @Schema(description = "PENDING until reviewed by an admin; only APPROVED documents are visible to doctors")
    private MerchantDocumentStatus status;

    @Schema(description = "UUID of the admin who reviewed this document, if any")
    private UUID reviewedById;

    @Schema(description = "Note left by the reviewer, e.g. reason for rejection")
    private String reviewNote;

    private OffsetDateTime reviewedAt;

    private OffsetDateTime createdAt;
}
