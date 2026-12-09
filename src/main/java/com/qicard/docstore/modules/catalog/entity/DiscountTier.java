package com.qicard.docstore.modules.catalog.entity;

import com.qicard.docstore.common.base.BaseEntity;import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;

@Entity
@Table(name = "discount_tiers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class DiscountTier extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_unit_id", nullable = false)
    private ProductUnit productUnit;

    /** Minimum quantity to qualify for this discount tier. */
    @Column(name = "min_qty", nullable = false)
    private int minQty;

    /** Discount percentage (0 < discount_pct <= 100). */
    @Column(name = "discount_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal discountPct;
}
