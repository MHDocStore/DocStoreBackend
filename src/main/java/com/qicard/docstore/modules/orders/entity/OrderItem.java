package com.qicard.docstore.modules.orders.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.modules.catalog.entity.Product;
import com.qicard.docstore.modules.catalog.enums.ProductStatus;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.orders.enums.ItemSettlementStatus;
import com.qicard.docstore.modules.orders.enums.OrderItemStatus;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import com.qicard.docstore.modules.users.entity.Captain;
import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.catalog.entity.ProductUnit;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "order_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class OrderItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "merchant_id", nullable = false)
    private Merchant merchant;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false )
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_unit_id", nullable = false)
    private ProductUnit productUnit;

    @Column(name = "qty", nullable = false)
    private int qty;

    /** Price per unit at the time the order was placed. */
    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    /** Flat discount amount applied to this line (0 if none). */
    @Column(name = "discount_price", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal discountPrice = BigDecimal.ZERO;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private OrderItemStatus status = OrderItemStatus.NEW;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "captain_phone")
    private Captain captain;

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

    @Column
    private String qrToken;

    @Column
    private OffsetDateTime shippedAt;

    @Column
    private OffsetDateTime deliveredAt;

    /** Why this item was cancelled (mandatory when the merchant cancels the whole order). */
    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    // ── Settlement (company ↔ merchant) money snapshot ─────────────────────────
    // Frozen at order-creation time from the config commission rates — must never move
    // retroactively if the config rate changes later. See SettlementService.

    /** Total money collected for this item: unitPrice × qty − discount for CARD, or
     *  installmentPrice × qty × months for INSTALLMENT — what the doctor is billed in total. */
    @Column(name = "merchant_gross_amount", precision = 14, scale = 2)
    private BigDecimal merchantGrossAmount;

    /** For CARD: the configured commission rate (1.00 / 2.00 / 3.00) that commissionAmount was
     *  derived from. For INSTALLMENT: the *effective* rate implied by the doctor's markup
     *  (commissionAmount / merchantNetAmount × 100) — informational only, not used to derive
     *  commissionAmount. */
    @Column(name = "commission_rate", precision = 5, scale = 2)
    private BigDecimal commissionRate;

    /** CARD: round(merchantGrossAmount * commissionRate / 100, 2). INSTALLMENT: the markup the
     *  doctor pays for the installment plan — merchantGrossAmount − merchantNetAmount. Either
     *  way, this is the company's earning on this item. */
    @Column(name = "commission_amount", precision = 14, scale = 2)
    private BigDecimal commissionAmount;

    /** What the company owes the merchant for this item. CARD: merchantGrossAmount −
     *  commissionAmount. INSTALLMENT: always the real sale price (unitPrice × qty − discount) —
     *  the merchant is paid in full regardless of the doctor's installment markup. */
    @Column(name = "merchant_net_amount", precision = 14, scale = 2)
    private BigDecimal merchantNetAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "settlement_status", nullable = false, length = 32)
    @Builder.Default
    private ItemSettlementStatus settlementStatus = ItemSettlementStatus.NOT_ELIGIBLE;

    /** Set once installment #1 of this item's schedule is settled — anchors every later due date. */
    @Column(name = "settlement_anchor_date")
    private java.time.LocalDate settlementAnchorDate;

}