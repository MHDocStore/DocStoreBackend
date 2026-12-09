package com.qicard.docstore.infrastructure.sms;

/**
 * Thrown when all SMS delivery attempts fail.
 * Caught in AuthService → returned to client as a 503 Service Unavailable.
 */
public class SmsDeliveryException extends RuntimeException {
    public SmsDeliveryException(String message) {
        super(message);
    }
    public SmsDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
