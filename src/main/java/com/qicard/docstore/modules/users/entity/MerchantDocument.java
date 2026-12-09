package com.qicard.docstore.modules.users.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.modules.users.enums.MerchantDocumentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "merchant_documents",
        indexes = {
                @Index(name = "idx_merchant_documents_merchant_id", columnList = "merchant_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
@AllArgsConstructor
public class MerchantDocument extends BaseEntity {

    @Column(name = "merchant_id", nullable = false)
    private UUID merchantId;

    @Column(name = "doc_link", nullable = false, length = 512)
    private String docLink;

    @Column(name = "doc_name", nullable = false, length = 255)
    private String docName;

    /**
     * PENDING until an admin reviews it. Only APPROVED documents are shown to
     * DOCTOR users (see MerchantDocumentService.getByMerchantId).
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private MerchantDocumentStatus status = MerchantDocumentStatus.PENDING;

    /** Admin who approved/rejected this document. Null while PENDING. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "review_note", columnDefinition = "TEXT")
    private String reviewNote;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;
}
