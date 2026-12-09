package com.qicard.docstore.common.logging;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.UUID;

@Component
@Order(1)  // runs before everything else
public class RequestIdFilter implements Filter {

    private static final String REQUEST_ID_HEADER = "X-Request-ID";
    private static final String MDC_KEY = "requestId";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        // Keep the "SSE-" MDC id set by RequestResponseLoggingFilter
        if (httpRequest.getRequestURI().startsWith(RequestResponseLoggingFilter.STREAM_PATH_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }

        // Use client-supplied ID (useful for Flutter app tracing) or generate one
        String requestId = httpRequest.getHeader(REQUEST_ID_HEADER);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString().substring(0, 8);
        }

        MDC.put(MDC_KEY, requestId);
        httpResponse.setHeader(REQUEST_ID_HEADER, requestId);  // echo it back to Flutter

        try {
            chain.doFilter(request, response);
        } finally {
            MDC.clear();  // MUST clear — threads are reused
        }
    }
}