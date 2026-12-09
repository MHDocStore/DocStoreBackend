package com.qicard.docstore.common.exceptions;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a phone number exceeds the OTP request limit
 * of 5 attempts within a 10-minute window.
 * Maps to HTTP 429 Too Many Requests.
 *
 * Place this file at:
 *   src/main/java/com/qicard/docstore/common/exceptions/OtpRateLimitExceededException.java
 */
public class OtpRateLimitExceededException extends DocStoreException {

    public OtpRateLimitExceededException(String phone, long remainingSeconds) {
        super(
                HttpStatus.TOO_MANY_REQUESTS,
                "OTP_RATE_LIMIT_EXCEEDED",
                "Too many OTP attempts for " + phone +
                ". Try again in " + remainingSeconds + " seconds."
        );
    }

    public OtpRateLimitExceededException(String phone) {
        super(
                HttpStatus.TOO_MANY_REQUESTS,
                "OTP_RATE_LIMIT_EXCEEDED",
                "Too many OTP attempts for " + phone + ". Try again in 10 minutes."
        );
    }
}
