package com.qicard.docstore.common.exceptions;

import org.springframework.http.HttpStatus;

import java.util.UUID;

/**
 * Thrown when a requested resource does not exist in the database.
 * Maps to HTTP 404 Not Found.
 *
 * All module-specific "not found" exceptions should extend this class.
 * Example: WalletNotFoundException, InstallmentPlanNotFoundException, etc.
 */
public abstract class ResourceNotFoundException extends DocStoreException {

    protected ResourceNotFoundException(String resourceName, String identifier) {
        super(
                HttpStatus.NOT_FOUND,
                "RESOURCE_NOT_FOUND",
                resourceName + " not found: " + identifier
        );
    }

    /**
     * Thrown when a wallet lookup by ID returns no result.
     * Maps to HTTP 404 Not Found.
     *
     * Place this file at:
     *   src/main/java/com/qicard/docstore/common/exceptions/WalletNotFoundException.java
     */
    public static class WalletNotFoundException extends ResourceNotFoundException {

        public WalletNotFoundException(UUID walletId) {
            super("Wallet", walletId.toString());
        }

        public WalletNotFoundException(String identifier) {
            super("Wallet", identifier);
        }
    }

    /**
     * Thrown when an installment plan lookup by ID returns no result.
     * Maps to HTTP 404 Not Found.
     *
     * Place this file at:
     *   src/main/java/com/qicard/docstore/common/exceptions/InstallmentPlanNotFoundException.java
     */
    public static class InstallmentPlanNotFoundException extends ResourceNotFoundException {

        public InstallmentPlanNotFoundException(UUID planId) {
            super("InstallmentPlan", planId.toString());
        }

        public InstallmentPlanNotFoundException(String identifier) {
            super("InstallmentPlan", identifier);
        }
    }

    /**
     * Thrown when a payment lookup by ID or gateway reference returns no result.
     * Maps to HTTP 404 Not Found.
     *
     * Place this file at:
     *   src/main/java/com/qicard/docstore/common/exceptions/PaymentNotFoundException.java
     */
    public static class PaymentNotFoundException extends ResourceNotFoundException {

        public PaymentNotFoundException(UUID paymentId) {
            super("Payment", paymentId.toString());
        }

        public PaymentNotFoundException(String gatewayRef) {
            super("Payment", "gatewayRef=" + gatewayRef);
        }
    }
}
