package com.qicard.docstore.modules.catalog.entity;

import com.qicard.docstore.common.base.BaseEntity;import com.qicard.docstore.modules.catalog.enums.UnitType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "product_units")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class ProductUnit extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit_type", nullable = false)
    private UnitType unitType;

    @Column(name = "price", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "quantity_in_stock", nullable = false)
    @Builder.Default
    private int quantityInStock = 0;

    /**
     * Direct discount price for this unit.
     * When set, this price is shown to the doctor instead of `price`,
     * the original price is displayed struck-through.
     * Used by the Flash Sales feed section.
     * Null means no active direct discount on this unit
     * (wholesale bulk discounts live in DiscountTier, not here).
     */
    @Column(name = "discount_price", precision = 15, scale = 2)
    private BigDecimal discountPrice;

    /**
     * Number of individual pieces contained in one BOX unit.
     * Null for PIECE units.
     * Used so the doctor can see "1 Box = 100 Pieces" on the product detail screen.
     */
    @Column(name = "pieces_per_box")
    private Integer piecesPerBox;

    @Column(name = "sku", unique = true)
    private String sku; // used in search for the product

    /**
     * Merchant-entered total price for buying this unit via the Non-Financed Installment plan.
     * Independent of {@code price} — the system never adds a markup to it; it is billed to the
     * doctor and split evenly across whatever number of months they choose. Null when
     * installments are not enabled for the product.
     */
    @Column(name = "installment_price", precision = 12, scale = 2)
    private BigDecimal installmentPrice;

    // ── Relationships ──────────────────────────────────────────

    @OneToMany(mappedBy = "productUnit", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<DiscountTier> discountTiers = new ArrayList<>();
}
