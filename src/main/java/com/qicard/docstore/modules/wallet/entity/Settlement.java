package com.qicard.docstore.modules.wallet.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.wallet.enums.SettlementStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;

@Entity
@Table(name = "settlements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class Settlement extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "merchant_id", nullable = false)
    private Merchant merchant;

    @Column(name = "amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "type", nullable = false)
    private String type;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private SettlementStatus status = SettlementStatus.PENDING;

    /** Finance team member who initiated this settlement, null for automated runs. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "initiated_by")
    private User initiatedBy;

    /** External transfer/bank reference for reconciliation. */
    @Column(name = "external_ref")
    private String externalRef;
}
