package com.qicard.docstore.common.constants;

/**
 * Translation keys used as the {@code message} attribute of Bean Validation
 * annotations (`@NotBlank`, `@Size`, `@Pattern`, ...) across request DTOs.
 *
 * GlobalExceptionHandler resolves each field's {@code defaultMessage} through
 * the translations table (scope=COMMON) using this string as the lookup key,
 * so validation errors are translated the same way DocStoreException errors
 * are — falling back to the key itself if no translation row exists.
 *
 * Deliberately generic/reusable (one key per *kind* of constraint, not one
 * per field) — 120+ annotations across the codebase share this small set
 * instead of each getting its own bespoke, hard-to-maintain translation row.
 * A few validations reuse existing ApiErrorCodes that already carry the
 * right meaning and translation (phone/email format, OTP, password).
 *
 * Place at: src/main/java/com/qicard/docstore/common/constants/ValidationMessageKeys.java
 */
public final class ValidationMessageKeys {

    private ValidationMessageKeys() {}

    public static final String REQUIRED        = "VALIDATION_REQUIRED";
    public static final String TOO_LONG         = "VALIDATION_TOO_LONG";
    public static final String TOO_SHORT        = "VALIDATION_TOO_SHORT";
    public static final String INVALID_FORMAT   = "VALIDATION_INVALID_FORMAT";
    public static final String MIN_VALUE        = "VALIDATION_MIN_VALUE";
    public static final String MAX_VALUE        = "VALIDATION_MAX_VALUE";
    public static final String QTY_MIN          = "VALIDATION_QTY_MIN";
}
