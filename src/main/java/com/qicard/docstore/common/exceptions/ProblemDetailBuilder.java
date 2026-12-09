package com.qicard.docstore.common.exceptions;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Factory for RFC 7807 ProblemDetail responses.
 *
 * All error responses follow this shape:
 * {
 *   "type":     "https://docstore.app/problems/not-found",
 *   "title":    "Not Found",
 *   "status":   404,
 *   "detail":   "Product with id X was not found.",
 *   "instance": "/api/v1/catalog/products/X",
 *   "errorCode": "not-found"          // ← custom property, always present
 *   "errors":   [ ... ]               // ← custom property, only on validation errors
 * }
 *
 * Place at: src/main/java/com/qicard/docstore/common/exceptions/ProblemDetailBuilder.java
 */
public final class ProblemDetailBuilder {

    private static final String BASE_URI = "https://docstore.app/problems/";

    private ProblemDetailBuilder() {}

    /**
     * Basic: status + errorCode + detail message.
     * Used by DocStoreException, SecurityException, IllegalArgumentException, etc.
     */
    public static ProblemDetail of(HttpStatus status, String errorCode, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create(BASE_URI + errorCode));
        pd.setTitle(status.getReasonPhrase());
        pd.setProperty("errorCode", errorCode);
        return pd;
    }

    /**
     * Validation variant: status + errorCode + detail + field errors list.
     * Used by MethodArgumentNotValidException and ConstraintViolationException.
     *
     * Each entry in {@code errors} is a Map with keys:
     *   "field", "message", (optionally) "rejected"
     */
    public static ProblemDetail of(
            HttpStatus status,
            String errorCode,
            String detail,
            List<Map<String, String>> errors) {

        ProblemDetail pd = of(status, errorCode, detail);
        pd.setProperty("errors", errors);
        return pd;
    }
}