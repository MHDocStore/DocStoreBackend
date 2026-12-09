package com.qicard.docstore.common.exceptions;

import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Thrown when a wallet debit or settlement is attempted but the
 * available (or pending) balance is less than the requested amount.
 * Maps to HTTP 422 Unprocessable Entity.
 *
 * Place this file at:
 *   src/main/java/com/qicard/docstore/common/exceptions/InsufficientBalanceException.java
 */
public class InsufficientBalanceException extends DocStoreException {

    public InsufficientBalanceException(UUID walletId, BigDecimal requested, BigDecimal available) {
        super(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "INSUFFICIENT_BALANCE",
                "Insufficient balance in wallet " + walletId +
                ". Requested: " + requested + ", Available: " + available
        );
    }

    public InsufficientBalanceException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "INSUFFICIENT_BALANCE", message);
    }
}
