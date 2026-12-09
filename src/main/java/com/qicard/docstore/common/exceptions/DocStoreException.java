package com.qicard.docstore.common.exceptions;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import lombok.Getter;

@Getter
@RequiredArgsConstructor
public class DocStoreException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    public DocStoreException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    // --- Static factory helpers (use these in your services) ---

    public static DocStoreException notFound(String message) {
        return new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.NOT_FOUND, message);
    }

    public static DocStoreException conflict(String message) {
        return new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.CONFLICT, message);
    }

    public static DocStoreException forbidden(String message) {
        return new DocStoreException(HttpStatus.FORBIDDEN, ApiErrorCodes.FORBIDDEN, message);
    }

    public static DocStoreException badRequest(String message) {
        return new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.BAD_REQUEST, message);
    }

    public static DocStoreException unprocessable(String message) {
        return new DocStoreException(HttpStatus.UNPROCESSABLE_ENTITY, ApiErrorCodes.BUSINESS_RULE_VIOLATION, message);
    }

    public static DocStoreException paymentFailed(String message) {
        return new DocStoreException(HttpStatus.PAYMENT_REQUIRED, ApiErrorCodes.PAYMENT_FAILED, message);
    }

    public static DocStoreException stockUnavailable(String message) {
        return new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.STOCK_UNAVAILABLE, message);
    }

    public static DocStoreException rateLimited(String message) {
        return new DocStoreException(HttpStatus.TOO_MANY_REQUESTS, ApiErrorCodes.RATE_LIMITED, message);
    }
}