package com.qicard.docstore.common.exceptions;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a payment state machine receives a transition that is not
 * allowed from the current state.
 *
 * Example: attempting to move a CAPTURED payment back to PENDING.
 * Maps to HTTP 409 Conflict.
 *
 * Place this file at:
 *   src/main/java/com/qicard/docstore/common/exceptions/InvalidPaymentStateTransitionException.java
 */
public class InvalidPaymentStateTransitionException extends DocStoreException {

    public InvalidPaymentStateTransitionException(String fromState, String toState) {
        super(
                HttpStatus.CONFLICT,
                "INVALID_PAYMENT_STATE_TRANSITION",
                "Invalid payment state transition: " + fromState + " → " + toState
        );
    }
}
