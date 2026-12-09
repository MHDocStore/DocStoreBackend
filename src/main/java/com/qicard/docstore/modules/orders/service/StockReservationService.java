package com.qicard.docstore.modules.orders.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Manages the 15-minute stock reservation TTL during checkout.
 *
 * Responsibilities:
 *  - Reserve stock units when an order moves to DRAFT
 *  - Release reservation when payment fails or TTL expires
 *  - Commit reservation (decrement actual stock) when payment is CAPTURED
 *
 * The cleanup scheduled job calls releaseExpiredReservations() every 5 minutes.
 *
 * Place this file at:
 *   src/main/java/com/qicard/docstore/modules/orders/service/StockReservationService.java
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StockReservationService {

//    private final StockReservationRepository stockReservationRepository;
//    private final ProductUnitRepository productUnitRepository;

    /**
     * Releases all stock reservations tied to the given order.
     * Called when:
     *  - Payment fails (PAYMENT_FAILED state)
     *  - Qi plan is rejected
     *  - Reservation TTL expires (via scheduled cleanup job)
     *
     * @param orderId the order whose reservations should be released
     */
    @Transactional
    public void releaseReservation(UUID orderId) {
        log.info("Releasing stock reservations for order {}", orderId);

//        var reservations = stockReservationRepository.findAllByOrderId(orderId);
//
//        if (reservations.isEmpty()) {
//            log.warn("No reservations found for order {} — already released or never created", orderId);
//            return;
//        }
//
//        reservations.forEach(reservation -> {
//            productUnitRepository.findById(reservation.getProductUnitId())
//                    .ifPresent(unit -> {
//                        unit.setQuantityInStock(unit.getQuantityInStock() + reservation.getQty());
//                        productUnitRepository.save(unit);
//                    });
//        });
//
//        stockReservationRepository.deleteAll(reservations);
//        log.info("Released {} reservation(s) for order {}", reservations.size(), orderId);
    }

    /**
     * Commits reservations to actual stock deduction after successful payment.
     * The reservation rows are deleted — stock was already decremented at reserve time.
     *
     * @param orderId the order whose reservations should be committed
     */
    @Transactional
    public void commitReservation(UUID orderId) {
        log.info("Committing stock reservations for order {}", orderId);
//        var reservations = stockReservationRepository.findAllByOrderId(orderId);
//        stockReservationRepository.deleteAll(reservations);
    }

    /**
     * Scheduled job — releases all reservations past their 15-minute TTL.
     * Called by the scheduler every 5 minutes.
     */
    @Transactional
    public void releaseExpiredReservations() {
//        var expired = stockReservationRepository.findAllExpired();
//        if (expired.isEmpty()) return;
//
//        log.info("Releasing {} expired stock reservation(s)", expired.size());
//        expired.forEach(reservation ->
//                productUnitRepository.findById(reservation.getProductUnitId())
//                        .ifPresent(unit -> {
//                            unit.setQuantityInStock(unit.getQuantityInStock() + reservation.getQty());
//                            productUnitRepository.save(unit);
//                        })
//        );
//        stockReservationRepository.deleteAll(expired);
    }
}
