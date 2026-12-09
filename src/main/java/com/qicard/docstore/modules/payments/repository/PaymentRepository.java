package com.qicard.docstore.modules.payments.repository;

import com.qicard.docstore.modules.payments.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    /**
     * Looks up a payment by idempotency key.
     * If found, the service returns it instead of creating a duplicate.
     */
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    /**
     * Looks up a payment by the gateway reference ID.
     * Used when an inbound webhook arrives.
     */
    Optional<Payment> findByGatewayRef(String gatewayRef);
}
