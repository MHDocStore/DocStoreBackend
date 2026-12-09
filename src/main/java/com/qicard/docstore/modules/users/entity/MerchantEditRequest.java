package com.qicard.docstore.modules.users.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.modules.users.enums.MerchantEditRequestStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * A merchant's self-service profile/store-info edit, staged for admin review.
 * A MERCHANT-role caller hitting PUT /merchants/{id} never touches the live
 * Merchant/User/UserProfile/MerchantContact rows directly — the requested
 * field changes land here as PENDING until an admin approves (applies them
 * via MerchantService#applyUpdate) or rejects them (discarded, live record
 * untouched). ADMIN/SALES_REP updates bypass this entirely and stay immediate.
 */
@Entity
@Table(
        name = "merchant_edit_requests",
        indexes = {
                @Index(name = "idx_merchant_edit_requests_merchant_id", columnList = "merchant_id"),
                @Index(name = "idx_merchant_edit_requests_status",      columnList = "status")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
@AllArgsConstructor
public class MerchantEditRequest extends BaseEntity {

    @Column(name = "merchant_id", nullable = false)
    private UUID merchantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submitted_by", nullable = false)
    private User submittedBy;

    /** The requested field changes — same shape as UpdateMerchantRequest, only non-null keys present. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "changes", columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> changes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private MerchantEditRequestStatus status = MerchantEditRequestStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "review_note", columnDefinition = "TEXT")
    private String reviewNote;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;
}
