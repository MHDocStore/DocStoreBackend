package com.qicard.docstore.common.constants;

/**
 * Canonical error codes used in ProblemDetail responses.
 *
 * These exact strings are sent in the "errorCode" field of every error response.
 * The Flutter frontend uses these constants in its switch/case logic to decide
 * how to display or handle each error.
 *
 * Keep this file in sync with:
 *   Flutter → lib/core/errors/api_error_codes.dart
 *
 * Naming convention: SCREAMING_SNAKE_CASE
 *
 * Place at: src/main/java/com/qicard/docstore/common/constants/ApiErrorCodes.java
 */
public final class ApiErrorCodes {

    private ApiErrorCodes() {}

    public static final String TRANSLATION_FAILED = "TRANSLATION_FAILED";
    public static final String CANCELLATION_REASON_REQUIRED = "CANCELLATION_REASON_REQUIRED";
    // ── Auth ──────────────────────────────────────────────────────────────────
    public static final String UNAUTHORIZED               = "UNAUTHORIZED";
    public static final String FORBIDDEN                  = "FORBIDDEN";
    public static final String OTP_RATE_LIMIT_EXCEEDED    = "OTP_RATE_LIMIT_EXCEEDED";
    public static final String OTP_INVALID                = "OTP_INVALID";
    public static final String OTP_EXPIRED                = "OTP_EXPIRED";
    public static final String SESSION_TOKEN_INVALID      = "SESSION_TOKEN_INVALID";
    public static final String SESSION_EXPIRED            = "SESSION_EXPIRED";
    public static final String SESSION_TOKEN_REUSED       = "SESSION_TOKEN_REUSED";
    public static final String REFRESH_TOKEN_INVALID      = "REFRESH_TOKEN_INVALID";
    public static final String REFRESH_TOKEN_REUSED       = "REFRESH_TOKEN_REUSED";
    public static final String REFRESH_TOKEN_EXPIRED      = "REFRESH_TOKEN_EXPIRED";
    public static final String PASSWORD_CHANGE_REQUIRED   = "PASSWORD_CHANGE_REQUIRED";
    public static final String INVALID_CREDENTIALS        = "INVALID_CREDENTIALS";

    // ── User / Registration ───────────────────────────────────────────────────
    public static final String USER_NOT_FOUND             = "USER_NOT_FOUND";
    public static final String PHONE_ALREADY_REGISTERED   = "PHONE_ALREADY_REGISTERED";
    public static final String EMAIL_ALREADY_REGISTERED   = "EMAIL_ALREADY_REGISTERED";
    public static final String IMDS_ALREADY_REGISTERED    = "IMDS_ALREADY_REGISTERED";
    public static final String USER_SUSPENDED             = "USER_SUSPENDED";
    public static final String ACCOUNT_DELETED             = "ACCOUNT_DELETED";
    public static final String TERMS_NOT_ACCEPTED         = "TERMS_NOT_ACCEPTED";
    public static final String KYC_REQUIRED               = "KYC_REQUIRED";
    public static final String CAPTAIN_ALREADY_ASSIGNED   = "CAPTAIN_ALREADY_ASSIGNED";
    public static final String NO_CAPTAIN_ASSIGNED   = "NO_CAPTAIN_ASSIGNED";
    public static final String CAPTAIN_NOT_ASSIGNED_TO_MERCHANT   = "CAPTAIN_NOT_ASSIGNED_TO_MERCHANT";

    // ── Password Reset ────────────────────────────────────────────────────────
    public static final String WEAK_PASSWORD              = "WEAK_PASSWORD";
    public static final String SAME_PASSWORD              = "SAME_PASSWORD";
    public static final String PASSWORD_MISMATCH          = "PASSWORD_MISMATCH";
    public static final String PASSWORD_REQUIRED          = "PASSWORD_REQUIRED";

    // ── Catalog / Products ───────────────────────────────────────────────────
    public static final String PRODUCT_NOT_FOUND          = "PRODUCT_NOT_FOUND";
    public static final String PRODUCT_NOT_AVAILABLE      = "PRODUCT_NOT_AVAILABLE";
    public static final String MERCHANT_NOT_FOUND         = "MERCHANT_NOT_FOUND";
    public static final String MERCHANT_DOCUMENT_NOT_FOUND        = "MERCHANT_DOCUMENT_NOT_FOUND";
    public static final String MERCHANT_DOCUMENT_ALREADY_REVIEWED = "MERCHANT_DOCUMENT_ALREADY_REVIEWED";
    public static final String MERCHANT_EDIT_REQUEST_NOT_FOUND        = "MERCHANT_EDIT_REQUEST_NOT_FOUND";
    public static final String MERCHANT_EDIT_REQUEST_ALREADY_REVIEWED = "MERCHANT_EDIT_REQUEST_ALREADY_REVIEWED";
    public static final String BRAND_ALREADY_EXISTS       = "BRAND_ALREADY_EXISTS";
    public static final String NO_UNITS                   = "NO_UNITS";
    public static final String SKU_TAKEN                  = "SKU_TAKEN";
    public static final String SPECIALITY_ALREADY_EXIST   = "SPECIALITY_ALREADY_EXIST";
    public static final String INSUFFICIENT_STOCK         = "INSUFFICIENT_STOCK";
    public static final String BRAND_NOT_FOUND            = "BRAND_NOT_FOUND";
    public static final String CATEGORY_NOT_FOUND         = "CATEGORY_NOT_FOUND";
    public static final String TIER_NOT_FOUND             = "TIER_NOT_FOUND";
    public static final String INVALID_STATUS             = "INVALID_STATUS";
    public static final String AD_NOT_FOUND               = "AD_NOT_FOUND";

    // ── Cart / Orders ─────────────────────────────────────────────────────────
    public static final String ORDER_NOT_FOUND            = "ORDER_NOT_FOUND";
    public static final String CART_EMPTY                 = "CART_EMPTY";
    public static final String STOCK_UNAVAILABLE          = "STOCK_UNAVAILABLE";
    public static final String PRICE_CHANGED              = "PRICE_CHANGED";
    public static final String ORDER_ALREADY_CONFIRMED    = "ORDER_ALREADY_CONFIRMED";
    public static final String INSTALLMENT_NOT_ELIGIBLE   = "INSTALLMENT_NOT_ELIGIBLE";
    /** No QICardID saved on the user's profile — required before checking installment eligibility. */
    public static final String QI_CARD_ID_REQUIRED        = "QI_CARD_ID_REQUIRED";
    /** Cart already has an installment item — AQSATI only supports one amount/countOfMonth
     *  per checkout, so at most one installment item is allowed in the cart at a time. */
    public static final String CART_INSTALLMENT_ITEM_LIMIT = "CART_INSTALLMENT_ITEM_LIMIT";
    public static final String INVALID_CART_DATA          = "INVALID_CART_DATA";
    public static final String INVALID_STATE          = "INVALID_STATE";
    public static final String INVALID_TOKEN          = "INVALID_TOKEN";
    public static final String INVALID_QR_PAYLOAD          = "INVALID_QR_PAYLOAD";

    // ── Settlement ────────────────────────────────────────────────────────────
    public static final String SETTLEMENT_INSTALLMENT_NOT_FOUND = "SETTLEMENT_INSTALLMENT_NOT_FOUND";
    public static final String SETTLEMENT_ALREADY_SETTLED       = "SETTLEMENT_ALREADY_SETTLED";
    public static final String SETTLEMENT_OUT_OF_ORDER          = "SETTLEMENT_OUT_OF_ORDER";
    public static final String SETTLEMENT_NOT_SETTLED           = "SETTLEMENT_NOT_SETTLED";
    public static final String SETTLEMENT_NOT_REVERSIBLE        = "SETTLEMENT_NOT_REVERSIBLE";
    public static final String INVALID_INSTALLMENT_MONTHS       = "INVALID_INSTALLMENT_MONTHS";
    public static final String INVALID_INSTALLMENT_PRICE        = "INVALID_INSTALLMENT_PRICE";
    /** Product-level: installments aren't enabled for this product/unit. Distinct from
     *  INSTALLMENT_NOT_ELIGIBLE, which is about card/payment-method eligibility. */
    public static final String PRODUCT_INSTALLMENT_NOT_AVAILABLE = "PRODUCT_INSTALLMENT_NOT_AVAILABLE";

    // ── Order Management (Merchant/Admin) ────────────────────────────────────
    /**
     * Order item not found in the system
     */
    public static final String ORDER_ITEM_NOT_FOUND       = "ORDER_ITEM_NOT_FOUND";

    /**
     * Invalid status transition attempted for an order
     * Used when: trying to transition from one status to another that is not allowed
     */
    public static final String INVALID_STATUS_TRANSITION  = "INVALID_STATUS_TRANSITION";

    /**
     * Invalid status transition attempted for an order item
     * Used when: trying to transition an item from one status to another that is not allowed
     */
    public static final String INVALID_ITEM_STATUS_TRANSITION = "INVALID_ITEM_STATUS_TRANSITION";

    /**
     * Invalid request or operation (generic)
     * Used when: item does not belong to the order, or request validation fails
     */
    public static final String INVALID_REQUEST            = "INVALID_REQUEST";

    /**
     * Order already processed and cannot be modified
     * Used when: attempting to cancel/modify an order that's already processed
     */
    public static final String ORDER_ALREADY_PROCESSED    = "ORDER_ALREADY_PROCESSED";

    /**
     * Bulk update partially failed
     * Used when: some orders in bulk update fail
     */
    public static final String BULK_UPDATE_PARTIAL_FAILURE = "BULK_UPDATE_PARTIAL_FAILURE";

    /**
     * Invalid filter parameters
     * Used when: date range is invalid (start > end) or filter parameters are malformed
     */
    public static final String INVALID_FILTER_PARAMS      = "INVALID_FILTER_PARAMS";

    // ── Address ──────────────────────────────────────────────────────────────
    /**
     * Address not found in the system
     */
    public static final String ADDRESS_NOT_FOUND          = "ADDRESS_NOT_FOUND";
    /** Attempted to remove the default flag or delete the user's only remaining address. */
    public static final String ADDRESS_ONLY_ONE_REMAINING = "ADDRESS_ONLY_ONE_REMAINING";

    // ── Product Units ────────────────────────────────────────────────────────
    /**
     * Product unit not found in the system
     */
    public static final String PRODUCT_UNIT_NOT_FOUND     = "PRODUCT_UNIT_NOT_FOUND";

    // ── Payments ──────────────────────────────────────────────────────────────
    public static final String PAYMENT_FAILED             = "PAYMENT_FAILED";
    public static final String QI_PLAN_REJECTED           = "QI_PLAN_REJECTED";

    /**
     * Refund processing failed
     * Used when: refund processing fails
     */
    public static final String REFUND_FAILED              = "REFUND_FAILED";

    /**
     * Invalid payment method
     * Used when: unsupported or invalid payment method is used
     */
    public static final String INVALID_PAYMENT_METHOD     = "INVALID_PAYMENT_METHOD";

    // ── Wallet / Finance ──────────────────────────────────────────────────────
    public static final String INSUFFICIENT_BALANCE       = "INSUFFICIENT_BALANCE";

    // ── Support / Tickets ────────────────────────────────────────────────────
    public static final String TICKET_NOT_FOUND           = "TICKET_NOT_FOUND";
    public static final String ADJUSTMENT_ALREADY_PENDING = "ADJUSTMENT_ALREADY_PENDING";

    // ── Permissions ───────────────────────────────────────────────────────────
    public static final String PERMISSION_DENIED          = "PERMISSION_DENIED";

    // ── Infrastructure ────────────────────────────────────────────────────────
    public static final String SMS_DELIVERY_FAILED        = "SMS_DELIVERY_FAILED";
    public static final String FILE_UPLOAD_FAILED         = "FILE_UPLOAD_FAILED";
    public static final String FILE_TYPE_NOT_ALLOWED      = "FILE_TYPE_NOT_ALLOWED";

    // ── General ───────────────────────────────────────────────────────────────
    public static final String OK                         = "OK";
    public static final String NOT_FOUND                  = "NOT_FOUND";
    public static final String CONFLICT                   = "CONFLICT";
    public static final String BAD_REQUEST                = "BAD_REQUEST";
    public static final String VALIDATION_ERROR           = "VALIDATION_ERROR";
    public static final String BUSINESS_RULE_VIOLATION    = "BUSINESS_RULE_VIOLATION";
    public static final String MALFORMED_REQUEST          = "MALFORMED_REQUEST";
    public static final String INTERNAL_ERROR             = "INTERNAL_ERROR";
    public static final String RATE_LIMITED               = "RATE_LIMITED";
    public static final String NETWORK_ERROR              = "NETWORK_ERROR";
    public static final String INVALID_PHONE_FORMAT       = "INVALID_PHONE_FORMAT";
    public static final String INVALID_EMAIL_FORMAT       = "INVALID_EMAIL_FORMAT";
    public static final String OTP_REQUIRED               = "OTP_REQUIRED";
}
