package com.qicard.docstore.modules.support.entity;

import com.qicard.docstore.common.base.BaseEntity;import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.support.enums.AdjustmentStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

@Entity
@Table(name = "ticket_adjustments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class TicketAdjustment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private SupportTicket ticket;

    /**
     * Type of adjustment requested (e.g. 'REFUND', 'REPLACEMENT', 'CREDIT').
     * Validated at service layer; String for extensibility.
     */
    @Column(name = "adjustment_type", nullable = false)
    private String adjustmentType;

    /** Previous value before the adjustment (audit trail). */
    @Column(name = "old_value")
    private String oldValue;

    /** New value being requested. */
    @Column(name = "new_value")
    private String newValue;

    /** Finance/senior agent who approved or rejected this adjustment. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private User approvedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private AdjustmentStatus status = AdjustmentStatus.PENDING;
}
