package com.qicard.docstore.common.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.ansi.AnsiColor;
import org.springframework.boot.ansi.AnsiOutput;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Logs every received request and every sent response as a banner-fenced block
 * of lines, so it stands out from ordinary business logs even though it flows
 * through the same console/file as everything else (business logs emitted
 * while the request is being handled appear between the two blocks, in order).
 *
 * Runs as a plain servlet filter (registered automatically by Spring Boot as a
 * @Component), so it sits outside the Spring Security chain and sees the raw
 * request before JwtAuthFilter runs and the final response after it's written.
 *
 * Bodies are cached via ContentCachingRequestWrapper/ContentCachingResponseWrapper
 * (must be copied back with copyBodyToResponse in a finally block, or the client
 * never receives anything). Sensitive fields/headers are redacted before logging
 * and bodies are truncated to avoid flooding logs with large payloads (file
 * uploads, PDF/Excel exports).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestResponseLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger("http.access");

    private static final String BANNER = "  "+"=".repeat(25) + "  ";

    private static final int MAX_BODY_LENGTH = 2000;

    // How much of the request body ContentCachingRequestWrapper is allowed to buffer in memory.
    // Larger than MAX_BODY_LENGTH so extractBody() still sees enough bytes to do its own
    // truncation/redaction rather than having Spring silently cut the body first.
    private static final int MAX_CACHED_BODY_BYTES = 10_000;

    // Paths that are noisy or carry no useful body (health checks, actuator).
    private static final Set<String> SKIP_PATHS = Set.of("/actuator/health");

    // SSE endpoints: ContentCachingResponseWrapper only copies buffered content back to the
    // real response in this filter's `finally` block, which — for an async SseEmitter response —
    // runs right when the controller hands the emitter back (i.e. essentially immediately), not
    // when the stream actually finishes. Every event pushed after that point through the wrapped
    // response stream sees inconsistent/delayed flushing to the underlying connection, which is
    // exactly the "events arrive several seconds late" symptom this was built to fix. There's also
    // nothing sensible to log anyway for a body that stays open and growing for up to 30 minutes.
    public static final String STREAM_PATH_PREFIX = "/api/v1/stream/";

    // Request/response bodies whose content-type isn't one of these are logged as "<binary>".
    private static final List<String> LOGGABLE_CONTENT_TYPES =
            List.of("application/json", "text/plain", "application/xml", "text/xml");

    // JSON keys whose values must never reach the logs.
    private static final Pattern SENSITIVE_FIELD = Pattern.compile(
            "(?i)\"([A-Za-z0-9_]*(?:password|token|secret|otp|totp|pin|cvv|cardNumber|ssn|nationalId|authorization)[A-Za-z0-9_]*)\"\\s*:\\s*\"[^\"]*\"");

    private static final Set<String> SENSITIVE_HEADERS = Set.of("authorization", "cookie", "set-cookie");

    // Prefix of the MDC requestId on SSE requests; SseNoiseTurboFilter keys off it to mute their
    // DEBUG/TRACE noise (SQL, security lookups) so only a single "[SSE]" line remains per reconnect.
    public static final String SSE_ID_PREFIX = "SSE-";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return SKIP_PATHS.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain chain
    ) throws ServletException, IOException {

        if (request.getRequestURI().startsWith(STREAM_PATH_PREFIX)) {
            doFilterSse(request, response, chain);
            return;
        }

        String requestId = UUID.randomUUID().toString();
        // Full UUID goes to the client header; logs use the first 8 chars to keep lines short and greppable.
        MDC.put("requestId", shortId(requestId));
        response.setHeader("X-Request-Id", requestId);

        ContentCachingRequestWrapper wrappedRequest = new ContentCachingRequestWrapper(request, MAX_CACHED_BODY_BYTES);
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);

        long startedAt = System.currentTimeMillis();
        logRequest(requestId, wrappedRequest);

        try {
            chain.doFilter(wrappedRequest, wrappedResponse);
        } finally {
            long durationMs = System.currentTimeMillis() - startedAt;
            logResponse(requestId, wrappedRequest, wrappedResponse, durationMs);
            wrappedResponse.copyBodyToResponse();
            MDC.remove("requestId");
        }
    }

    /**
     * SSE requests are passed through untouched (no body wrappers - see STREAM_PATH_PREFIX) and
     * logged as ONE compact line tagged "[SSE]". Their MDC requestId starts with "SSE-" so every
     * other line emitted on this thread is recognisable, and SseNoiseTurboFilter drops its
     * DEBUG/TRACE lines.
     */
    private void doFilterSse(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        MDC.put("requestId", SSE_ID_PREFIX + shortId(UUID.randomUUID().toString()).substring(0, 6));
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove("requestId");
        }
    }

    private static String shortId(String uuid) {
        return uuid.substring(0, 8);
    }

    private void logRequest(String requestId, ContentCachingRequestWrapper request) {
        String query = request.getQueryString();
        String url = request.getRequestURL().toString() + (query == null ? "" : "?" + query);
        String body = extractBody(request.getContentAsByteArray(), request.getContentType());

        log.info(AnsiOutput.toString(AnsiColor.BRIGHT_GREEN,
                BANNER + "REQUEST " + shortId(requestId) + " " + request.getMethod() + " " + request.getRequestURI() + BANNER,
                AnsiColor.DEFAULT));
        // requestId is printed in every line's text (not just relied on via MDC/[%X{requestId}]
        // in the console pattern) because MDC display isn't reliable for correlating the
        // response block back to its request block - see the format doc for why.
        log.info("Request URL: {}", url);
        log.info(
                "Requested API: method={} path={} remoteAddr={} xForwardedFor={} xRealIp={} user={}",
                request.getMethod(),
                request.getRequestURI(),
                request.getRemoteAddr(),
                request.getHeader("X-Forwarded-For"),
                request.getHeader("X-Real-IP"),
                currentUser()
        );
        log.info("Request Headers: {}", requestHeaders(request));
        log.info("Request Body:{}", coloredBody(AnsiColor.GREEN, body));
        printBlankLines();
    }

    private void logResponse(
            String requestId,
            ContentCachingRequestWrapper request,
            ContentCachingResponseWrapper response,
            long durationMs
    ) {
        String resBody = extractBody(response.getContentAsByteArray(), response.getContentType());

        log.info(AnsiOutput.toString(AnsiColor.BRIGHT_BLUE,
                BANNER + "RESPONSE " + shortId(requestId) + " " + response.getStatus() + " " + durationMs + "ms" + BANNER,
                AnsiColor.DEFAULT));
        log.info("Response: method={} path={} status={} durationMs={} user={}",
                request.getMethod(), request.getRequestURI(), response.getStatus(), durationMs, currentUser());
        log.info("Response Headers: {}", responseHeaders(response));
        log.info("Response Body:{}", coloredBody(AnsiColor.BLUE, resBody));
        printBlankLines();
    }

    // Bypasses the logback pattern entirely so the separator is a genuinely empty line
    // (no timestamp/level/logger prefix) - log.info("") would still carry the full prefix.
    private void printBlankLines() {
        if (log.isInfoEnabled()) {
            System.out.println();
            System.out.println();
        }
    }

    private String currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return "anonymous";
        }
        return auth.getName();
    }

    // Label stays on the normal log line; the body goes on the next line, colored.
    // The 2nd line has no timestamp/level prefix, so it reads as a clean block.
    private static String coloredBody(AnsiColor color, String body) {
        return "\n" + AnsiOutput.toString(color, body, AnsiColor.DEFAULT);
    }

    private String extractBody(byte[] content, String contentType) {
        if (content == null || content.length == 0) {
            return "-";
        }
        if (contentType == null || LOGGABLE_CONTENT_TYPES.stream().noneMatch(contentType::startsWith)) {
            return "<binary:" + content.length + "b>";
        }

        String body = new String(content, StandardCharsets.UTF_8);
        body = SENSITIVE_FIELD.matcher(body).replaceAll("\"$1\":\"***\"");

        if (body.length() > MAX_BODY_LENGTH) {
            body = body.substring(0, MAX_BODY_LENGTH) + "...<truncated>";
        }
        return body;
    }

    private String requestHeaders(HttpServletRequest request) {
        Enumeration<String> names = request.getHeaderNames();
        if (names == null) {
            return "{}";
        }
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (String name : Collections.list(names)) {
            if (!first) sb.append(", ");
            first = false;
            sb.append(name).append("=").append(isSensitiveHeader(name) ? "***" : request.getHeader(name));
        }
        return sb.append("}").toString();
    }

    private String responseHeaders(HttpServletResponse response) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (String name : response.getHeaderNames()) {
            if (!first) sb.append(", ");
            first = false;
            sb.append(name).append("=").append(isSensitiveHeader(name) ? "***" : response.getHeader(name));
        }
        return sb.append("}").toString();
    }

    private boolean isSensitiveHeader(String name) {
        return SENSITIVE_HEADERS.contains(name.toLowerCase());
    }
}
