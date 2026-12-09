package com.qicard.docstore.modules.kyc.entity;

import com.qicard.docstore.common.base.BaseEntity;import com.qicard.docstore.common.enums.KycStatus;
import com.qicard.docstore.modules.users.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;

@Entity
@Table(name = "kyc_submissions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class KycSubmission extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /**
     * Type of document submitted (e.g. 'NATIONAL_ID', 'MEDICAL_LICENSE').
     * Kept as String for extensibility; validate allowed values in the service layer.
     */
    @Column(name = "document_type", nullable = false)
    private String documentType;

    /** Firebase Storage URL of the uploaded document. */
    @Column(name = "file_url", nullable = false)
    private String fileUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private KycStatus status = KycStatus.SUBMITTED;

    /** Support/compliance agent who reviewed this submission. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewer_id")
    private User reviewer;

    @Column(name = "review_note", columnDefinition = "TEXT")
    private String reviewNote;

    @CreationTimestamp
    @Column(name = "submitted_at", updatable = false)
    private OffsetDateTime submittedAt;

    @UpdateTimestamp
    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;
}
