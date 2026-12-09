package com.qicard.docstore.modules.orders.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.modules.catalog.entity.ProductUnit;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A single line item inside a Cart.
 *
 * Key design decisions:
 * - snapshotPrice is locked at the moment the item is added to cart.
 *   It is the "agreed price" at add-time and is used for display.
 * - Before checkout, CartService.validateCart() re-fetches the live price
 *   and compares it against snapshotPrice to detect price drift.
 * - qty is the requested quantity in the chosen unit (piece or box).
 */
@Entity
@Table(name = "cart_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CartItem extends BaseEntity {

    /**
     * The cart this item belongs to.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cart_id", nullable = false)
    private Cart cart;

    /**
     * The specific product unit (PIECE or BOX) the doctor is ordering.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_unit_id", nullable = false)
    private ProductUnit productUnit;

    /**
     * Quantity requested in terms of the chosen unit type.
     */
    @Column(name = "qty", nullable = false)
    private int qty;

    /**
     * Price per unit at the time of adding to cart.
     * Locked here — NOT updated when the merchant changes the price.
     * Pre-checkout validation will detect drift between this and the live price.
     */
    @Column(name = "snapshot_price", nullable = false, precision = 15, scale = 3)
    private BigDecimal snapshotPrice;

    @Column
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private PaymentType paymentType = PaymentType.CARD;

    @Column
    @Enumerated(EnumType.STRING)
    private InstallmentType installmentType;

    @Column
    private BigDecimal installmentPrice;

    @Column
    private Integer installmentMonths;


    /**
     * Optional note from the doctor to the merchant about this specific item.
     * Example: "Please pack individually."
     */
    @Column(name = "buyer_note", length = 500)
    private String buyerNote;


}
