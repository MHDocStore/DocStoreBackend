package com.qicard.docstore.modules.payments.Services;

import com.qicard.docstore.modules.payments.entity.Payment;
import com.qicard.docstore.modules.payments.enums.PaymentStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class PaymentService {
    public Payment initiateCardPayment(UUID id, BigDecimal bigDecimal, String idempotencyKey) {
        return null;
    }

    public void processCardWebhook(String gatewayRef, PaymentStatus paymentStatus) {
    }
}
