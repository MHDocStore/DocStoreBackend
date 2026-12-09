package com.qicard.docstore.common.exceptions;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.utils.TranslationCacheManager;
import com.qicard.docstore.infrastructure.sms.SmsDeliveryException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Global exception handler.
 *
 * ALL error responses are RFC 7807 application/problem+json.
 *
 * Flutter Dio client reads:
 *   response.data['errorCode']  — machine-readable code for switch logic
 *   response.data['detail']     — human-readable message to show users
 *   response.data['errors']     — field-level list (validation only)
 *
 * Translation: every response's "detail" is resolved by looking up the
 * response's errorCode in the `translations` table (scope=COMMON) for the
 * request's `lang` header. This means services do NOT need to translate
 * messages themselves when throwing DocStoreException — just throw with the
 * right ApiErrorCodes constant and a sensible fallback message (used only if
 * no translation row exists yet for that code).
 *
 * Stack traces are NEVER included in responses.
 *
 * Place at: src/main/java/com/qicard/docstore/common/exceptions/GlobalExceptionHandler.java
 */
@RestControllerAdvice
@Slf4j
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private final TranslationCacheManager translationCacheManager;

    // ── 1. DocStoreException (your main business exception) ───────────────────

    @ExceptionHandler(DocStoreException.class)
    public ResponseEntity<ProblemDetail> handleDocStore(
            DocStoreException ex, HttpServletRequest request) {

        log.warn("Business error [{}] at {}: {}", ex.getErrorCode(),
                request.getRequestURI(), ex.getMessage());

        String lang = resolveLang(request);
        ProblemDetail problem = ProblemDetailBuilder.of(
                ex.getStatus(), ex.getErrorCode(), translate(ex.getErrorCode(), ex.getMessage(), lang));
        problem.setInstance(URI.create(request.getRequestURI()));

        return ResponseEntity
                .status(ex.getStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    // ── 2. OTP rate limit ─────────────────────────────────────────────────────

    @ExceptionHandler(OtpRateLimitExceededException.class)
    public ResponseEntity<ProblemDetail> handleOtpRateLimit(
            OtpRateLimitExceededException ex, HttpServletRequest request) {

        log.warn("OTP rate limit exceeded at {}: {}", request.getRequestURI(), ex.getMessage());

        String lang = resolveLang(request);
        ProblemDetail problem = ProblemDetailBuilder.of(
                HttpStatus.TOO_MANY_REQUESTS, ApiErrorCodes.OTP_RATE_LIMIT_EXCEEDED,
                translate(ApiErrorCodes.OTP_RATE_LIMIT_EXCEEDED, ex.getMessage(), lang));
        problem.setInstance(URI.create(request.getRequestURI()));

        return ResponseEntity
                .status(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    // ── 2b. SMS delivery failure — infra/3rd-party outage, not a client mistake ─

    @ExceptionHandler(SmsDeliveryException.class)
    public ResponseEntity<ProblemDetail> handleSmsDeliveryFailure(
            SmsDeliveryException ex, HttpServletRequest request) {

        log.error("SMS delivery failed at {}: {}", request.getRequestURI(), ex.getMessage(), ex);

        String lang = resolveLang(request);
        ProblemDetail problem = ProblemDetailBuilder.of(
                HttpStatus.SERVICE_UNAVAILABLE, ApiErrorCodes.SMS_DELIVERY_FAILED,
                translate(ApiErrorCodes.SMS_DELIVERY_FAILED, ex.getMessage(), lang));
        problem.setInstance(URI.create(request.getRequestURI()));

        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    // ── 3. Bean Validation — @Valid on request bodies ─────────────────────────

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String lang = resolveLang(headers);
        String path = extractPath(request);

        List<Map<String, String>> fieldErrors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(e -> Map.of(
                        "field",    e.getField(),
                        "message",  translate(resolveMessage(e), resolveMessage(e), lang),
                        "rejected", e.getRejectedValue() == null
                                ? "null"
                                : e.getRejectedValue().toString()
                ))
                .toList();

        log.warn("Validation failed on {}: {} field error(s)", path, fieldErrors.size());

        ProblemDetail problem = ProblemDetailBuilder.of(
                HttpStatus.UNPROCESSABLE_ENTITY,
                ApiErrorCodes.VALIDATION_ERROR,
                translate(ApiErrorCodes.VALIDATION_ERROR, "Please check the highlighted fields.", lang),
                fieldErrors
        );
        problem.setInstance(URI.create(path));

        return ResponseEntity
                .status(HttpStatus.UNPROCESSABLE_ENTITY)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    // ── 4. @Validated on path/query params ────────────────────────────────────

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {

        String lang = resolveLang(request);

        List<Map<String, String>> violations = ex.getConstraintViolations()
                .stream()
                .map(v -> Map.of(
                        "field",   v.getPropertyPath().toString(),
                        "message", translate(v.getMessage(), v.getMessage(), lang)
                ))
                .toList();

        ProblemDetail problem = ProblemDetailBuilder.of(
                HttpStatus.UNPROCESSABLE_ENTITY,
                ApiErrorCodes.VALIDATION_ERROR,
                translate(ApiErrorCodes.VALIDATION_ERROR, "Please check the highlighted fields.", lang),
                violations
        );
        problem.setInstance(URI.create(request.getRequestURI()));

        return ResponseEntity
                .status(HttpStatus.UNPROCESSABLE_ENTITY)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    // ── 5. Malformed JSON body ─────────────────────────────────────────────────

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String lang = resolveLang(headers);
        log.warn("Malformed JSON: {}", ex.getMessage());

        ProblemDetail problem = ProblemDetailBuilder.of(
                HttpStatus.BAD_REQUEST,
                ApiErrorCodes.MALFORMED_REQUEST,
                translate(ApiErrorCodes.MALFORMED_REQUEST, "The request could not be understood.", lang)
        );
        problem.setInstance(URI.create(extractPath(request)));

        return ResponseEntity
                .badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    // ── 5b. Query/path param type mismatch or missing — e.g. a blank/invalid
    // ?actorUserId= that can't convert to UUID. Without these overrides both
    // fall through to the generic 500 catch-all below, hiding a plain 400. ──

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String lang = resolveLang(headers);
        String path = extractPath(request);

        log.warn("Type mismatch at {}: {}", path, ex.getMessage());

        ProblemDetail problem = ProblemDetailBuilder.of(
                HttpStatus.BAD_REQUEST,
                ApiErrorCodes.BAD_REQUEST,
                translate(ApiErrorCodes.BAD_REQUEST, "Invalid request.", lang)
        );
        problem.setInstance(URI.create(path));

        return ResponseEntity
                .badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String lang = resolveLang(headers);
        String path = extractPath(request);

        log.warn("Missing request parameter at {}: {}", path, ex.getMessage());

        ProblemDetail problem = ProblemDetailBuilder.of(
                HttpStatus.BAD_REQUEST,
                ApiErrorCodes.BAD_REQUEST,
                translate(ApiErrorCodes.BAD_REQUEST, "Invalid request.", lang)
        );
        problem.setInstance(URI.create(path));

        return ResponseEntity
                .badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    // ── 6. Spring Security — 401 Unauthorized ─────────────────────────────────

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuth(
            AuthenticationException ex, HttpServletRequest request) {
        String lang = resolveLang(request);
        ProblemDetail problem = ProblemDetailBuilder.of(
                HttpStatus.UNAUTHORIZED, ApiErrorCodes.UNAUTHORIZED,
                translate(ApiErrorCodes.UNAUTHORIZED, "Please log in to continue.", lang)
                );
        problem.setInstance(URI.create(request.getRequestURI()));

        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    // ── 7. Spring Security — 403 Forbidden ────────────────────────────────────

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccess(
            AccessDeniedException ex, HttpServletRequest request) {
        String lang = resolveLang(request);
        ProblemDetail problem = ProblemDetailBuilder.of(
                HttpStatus.FORBIDDEN, ApiErrorCodes.FORBIDDEN,
                translate(ApiErrorCodes.FORBIDDEN, "You do not have permission to do that.", lang)
                );
        problem.setInstance(URI.create(request.getRequestURI()));

        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    // ── 8. IllegalArgumentException ───────────────────────────────────────────

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ProblemDetail> handleIllegalArgument(
            IllegalArgumentException ex, HttpServletRequest request) {
        String lang = resolveLang(request);
        log.warn("Illegal argument at {}: {}", request.getRequestURI(), ex.getMessage());

        ProblemDetail problem = ProblemDetailBuilder.of(
                HttpStatus.BAD_REQUEST, ApiErrorCodes.BAD_REQUEST,
                translate(ApiErrorCodes.BAD_REQUEST, "Invalid request.", lang)
                );
        problem.setInstance(URI.create(request.getRequestURI()));

        return ResponseEntity
                .badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    // ── 9. Catch-all ──────────────────────────────────────────────────────────

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleAll(
            Exception ex, HttpServletRequest request) {
        String lang = resolveLang(request);
        log.error("Unhandled exception at {}: {}", request.getRequestURI(), ex.getMessage(), ex);

        ProblemDetail problem = ProblemDetailBuilder.of(
                HttpStatus.INTERNAL_SERVER_ERROR,
                ApiErrorCodes.INTERNAL_ERROR,
                translate(ApiErrorCodes.INTERNAL_ERROR, "Something went wrong on our end.", lang)
        );
        problem.setInstance(URI.create(request.getRequestURI()));

        return ResponseEntity
                .internalServerError()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * Resolves the "detail" text for an error response: prefers the translated
     * copy for {@code errorCode}/{@code lang} from the translations table, and
     * falls back to the exception's own message when no translation row exists
     * yet (keeps behavior visible instead of silently blank).
     */
    private String translate(String errorCode, String fallback, String lang) {
        String translated = translationCacheManager.getCommonTranslationValue(errorCode, lang);
        return translated != null ? translated : fallback;
    }

    private String resolveMessage(FieldError error) {
        return error.getDefaultMessage() != null ? error.getDefaultMessage() : "Invalid value";
    }

    private String resolveLang(HttpServletRequest request) {
        return resolveLang(request.getHeader("lang"));
    }

    private String resolveLang(HttpHeaders headers) {
        return resolveLang(headers.getFirst("lang"));
    }

    private String resolveLang(String lang) {
        return lang == null ? "en" : lang;
    }

    private String extractPath(WebRequest request) {
        return ((jakarta.servlet.http.HttpServletRequest)
                ((org.springframework.web.context.request.ServletWebRequest) request)
                        .getNativeRequest()).getRequestURI();
    }
}
