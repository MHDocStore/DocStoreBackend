package com.qicard.docstore.modules.orders.entity;

import com.qicard.docstore.common.base.BaseEntity;import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.orders.enums.OrderStatus;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import com.qicard.docstore.modules.users.entity.Address;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class Order extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private OrderStatus status = OrderStatus.NEW;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "address_id")
    private Address address;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_type", nullable = false)
    private PaymentType paymentType;

    /**
     * The order number — both the human-visible id ("order #K3F9Q") and the exactly-once
     * key for order creation.
     *
     * <p>5 characters (6 once the sequence passes 32^5 orders), issued by
     * {@code OrderCodeGenerator} from a database sequence, so it is unique across the whole
     * system and never reused. The doctor's app reserves one via
     * {@code GET /api/v1/orders/next-code} and sends it back as the idempotency key when it
     * creates the order — which is why a short code can still do the retry job: the value
     * is short because the sequence guarantees uniqueness, not the length.
     */
    @Column(name = "idempotency_key", nullable = false, unique = true)
    private String idempotencyKey;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    // Set only when paymentType == INSTALLMENT — AQSATI's own installment/operation
    // reference from CreateInstallment, kept for reconciliation and future
    // installment-action calls (cancel/confirm) which need `installmentId`.
    @Column(name = "aqsati_installment_id", length = 64)
    private String aqsatiInstallmentId;

    @Column(name = "aqsati_operation_id", length = 64)
    private String aqsatiOperationId;

    // ── Relationships ──────────────────────────────────────────

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL,
               orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<OrderItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL,
               orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<OrderTimeline> timeline = new ArrayList<>();
}
