package com.qicard.docstore.common.exceptions;

import com.qicard.docstore.modules.orders.dto.response.CartValidationResponse;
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
public class InvalidCartItemsException extends DocStoreException {

    public InvalidCartItemsException(CartValidationResponse cartValidationResponse) {
        super(
                HttpStatus.CONFLICT,
                "INVALID_CART_DATA",
                "One or more items in your cart are no longer valid."
                );
    }
}
