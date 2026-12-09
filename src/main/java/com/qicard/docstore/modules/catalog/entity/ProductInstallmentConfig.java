package com.qicard.docstore.modules.catalog.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

@Entity
@Table(name = "product_installment_config")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class ProductInstallmentConfig extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, unique = true)
    private Product product;

    /** Whether installment payment is available for this product. */
    @Column(name = "available", nullable = false)
    @Builder.Default
    private boolean available = false;

    /** NON_FINANCED (Non-Financed Installment) is the only plan offered in any current client flow. */
    @Column(name = "installment_type", nullable = false)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private InstallmentType type = InstallmentType.NON_FINANCED;
}
