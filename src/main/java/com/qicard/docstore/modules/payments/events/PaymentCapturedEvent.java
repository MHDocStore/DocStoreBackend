// ─────────────────────────────────────────────────────────────────────────────
// FILE 1: PaymentCapturedEvent.java
// Path: src/main/java/com/qicard/docstore/modules/payments/events/PaymentCapturedEvent.java
// ─────────────────────────────────────────────────────────────────────────────
package com.qicard.docstore.modules.payments.events;

import com.qicard.docstore.modules.payments.entity.Payment;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Published when a card payment transitions to CAPTURED status.
 *
 * Listeners:
 *  - Orders module  → confirms the order (DRAFT → CONFIRMED)
 *  - Wallet module  → credits merchant pending balance
 *  - Firestore mirror → updates real-time order tracking
 *
 * Spring's ApplicationEvent is used so listeners stay decoupled
 * from the Payments module — no direct method calls between modules.
 */
@Getter
public class PaymentCapturedEvent extends ApplicationEvent {

    private final UUID paymentId;
    private final UUID orderId;
    private final BigDecimal amount;

    public PaymentCapturedEvent(Object source, Payment payment) {
        super(source);
        this.paymentId = payment.getId();
        this.orderId   = payment.getOrder().getId();
        this.amount    = payment.getAmount();
    }
}
