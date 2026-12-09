package com.qicard.docstore.modules.payments.controller;

import com.docstore.modules.payments.dto.PaymentNotificationDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);

    @jakarta.annotation.PostConstruct
    void init() {
        log.info(">>> PaymentController registered");
    }

    @PostMapping("/notificationDetails")
    public ResponseEntity<Void> notificationUrl(@RequestBody PaymentNotificationDto payment) {
        log.info("Payment notification received: paymentId={}, requestId={}, status={}",
                payment.getPaymentId(), payment.getRequestId(), payment.getStatus());
        // TODO: update order/installment status based on payment.getStatus()
        return ResponseEntity.ok().build();
    }
    @PostMapping("/finish")
    public ResponseEntity<Void> finishUrl(@RequestBody PaymentNotificationDto payment) {
        log.info("Payment finish url received: paymentId={}, requestId={}, status={}",
                payment.getPaymentId(), payment.getRequestId(), payment.getStatus());
        return ResponseEntity.ok().build();
    }
}
