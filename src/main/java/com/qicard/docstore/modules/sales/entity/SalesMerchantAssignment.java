package com.qicard.docstore.modules.sales.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.modules.sales.enums.OnboardingAssignStatus;
import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.users.entity.User;
import jakarta.persistence.*;
import lombok.*;


@Entity
@Table(
        name = "sales_merchant_assignments",
        indexes = {
                @Index(name = "idx_sma_sales_rep_id",  columnList = "sales_rep_id"),
                @Index(name = "idx_sma_merchant_id",    columnList = "merchant_id")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
@AllArgsConstructor
public class SalesMerchantAssignment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sales_rep_id", nullable = false)
    private User salesRep; // User with role = SALES_REP

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "merchant_id", nullable = false)
    private Merchant merchant;

    @Enumerated(EnumType.STRING)
    @Column(name = "onboarding_status", nullable = false, length = 32)
    @Builder.Default
    private OnboardingAssignStatus onboardingStatus = OnboardingAssignStatus.IN_PROGRESS;
}