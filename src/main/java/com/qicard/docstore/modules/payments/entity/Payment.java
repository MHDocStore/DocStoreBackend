package com.qicard.docstore.modules.payments.entity;

import com.qicard.docstore.common.base.BaseEntity;import com.qicard.docstore.modules.orders.entity.Order;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import com.qicard.docstore.modules.payments.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.Map;

@Entity
@Table(
    name = "payments",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_payments_order_idempotency",
        columnNames = {"order_id", "idempotency_key"}
    )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class Payment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private PaymentType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private PaymentStatus status = PaymentStatus.PENDING;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    /** External reference returned by the payment gateway (CARD / QI). */
    @Column(name = "gateway_ref")
    private String gatewayRef;

    /** Raw gateway callback/response payload stored for audit and debugging. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "gateway_response", columnDefinition = "jsonb")
    private Map<String, Object> gatewayResponse;

    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;
}
