package com.qicard.docstore.modules.orders.service;

import com.qicard.docstore.modules.payments.events.PaymentCapturedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * Thin wrapper around Spring's ApplicationEventPublisher.
 *
 * Why a wrapper instead of injecting ApplicationEventPublisher directly?
 *  - Makes PaymentService unit-testable: we mock OrderEventPublisher instead
 *    of dealing with the real Spring event bus in tests.
 *  - Gives a single place to add logging, metrics, or async behaviour later
 *    without touching every service that publishes events.
 *
 * Place this file at:
 *   src/main/java/com/qicard/docstore/modules/orders/service/OrderEventPublisher.java
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderEventPublisher {

    private final ApplicationEventPublisher applicationEventPublisher;

    /**
     * Publishes a PaymentCapturedEvent to all registered Spring listeners.
     *
     * Current listeners:
     *  - OrderService        → transitions order DRAFT → CONFIRMED
     *  - WalletService       → credits merchant pending balance
     *  - FirestoreMirrorService → updates real-time tracking document
     *  - NotificationService → sends FCM push to doctor
     *
     * @param event the event built by PaymentService after CAPTURED webhook
     */
    public void publishPaymentCaptured(PaymentCapturedEvent event) {
        log.info("Publishing PaymentCapturedEvent for order {}", event.getOrderId());
        applicationEventPublisher.publishEvent(event);
    }
}
