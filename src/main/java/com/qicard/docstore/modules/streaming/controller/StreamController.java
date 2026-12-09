package com.qicard.docstore.modules.streaming.controller;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.streaming.service.DashboardEventBus;
import com.qicard.docstore.modules.streaming.service.OrderTimelineStream;
import com.qicard.docstore.modules.orders.service.OrderService;
import com.qicard.docstore.modules.users.enums.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

/**
 * Live dashboard stream (SSE).
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/stream")
@RequiredArgsConstructor
@Tag(name = "Dashboard Stream", description = "Server-Sent Events feed for live order/stock updates")
public class StreamController {

    private static final long CONNECTION_TIMEOUT_MILLIS = 30 * 60 * 1000L; // 30 minutes

    private final DashboardEventBus eventBus;
    private final OrderTimelineStream timelineStream;
    private final OrderService orderService;

    @GetMapping(path = "/dashboard", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT', 'MERCHANT')")
    @Operation(
            summary = "Live dashboard stream (SSE)",
            description = "MERCHANT tokens are always scoped to their own merchantId — any ?merchantId= " +
                    "passed by a merchant client is ignored in favour of the JWT's merchantId claim. " +
                    "ADMIN/SUPPORT may pass ?merchantId=... to scope to one merchant, or omit it for the " +
                    "global feed across all merchants. " +
                    "Pass Last-Event-ID (header or ?lastEventId=) to replay missed events on reconnect."
    )
    public SseEmitter stream(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @RequestParam(required = false) UUID merchantId,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventIdHeader,
            @RequestParam(value = "lastEventId", required = false) Long lastEventIdParam,
            HttpServletResponse response
    ) {
        disableProxyBuffering(response);

        Long lastEventId = lastEventIdHeader != null ? Long.valueOf(lastEventIdHeader) : lastEventIdParam;

        UUID effectiveMerchantId = principal.role() == UserRole.MERCHANT
                ? principal.merchantId()
                : merchantId;

        if (effectiveMerchantId != null) {
            log.info("SSE subscribe: merchant {}", effectiveMerchantId);
            return eventBus.subscribeMerchant(effectiveMerchantId, lastEventId, CONNECTION_TIMEOUT_MILLIS);
        }

        log.info("SSE subscribe: global");
        return eventBus.subscribeGlobal(lastEventId, CONNECTION_TIMEOUT_MILLIS);
    }

    /**
     * Belt-and-braces against any reverse proxy sitting in front of this instance (Railway's
     * edge included) that buffers a streamed response until enough bytes accumulate or a timeout
     * elapses — the de facto standard way to opt a response out of that, honored by nginx and
     * several other proxies even though it's not a formal HTTP header.
     */
    private void disableProxyBuffering(HttpServletResponse response) {
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-cache");
    }

    @GetMapping(path = "/orders/{orderId}/timeline", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAnyRole('DOCTOR', 'MERCHANT', 'ADMIN', 'SUPPORT')")
    @Operation(
            summary = "Live order timeline stream (SSE)",
            description = "Streams '" + OrderTimelineStream.EVENT_NAME + "' events as new entries are " +
                    "appended to this order's timeline (created, shipped, cancelled, ...). " +
                    "Load GET /api/v1/orders/{orderId}/timeline first for the history snapshot, then " +
                    "subscribe here and de-duplicate by entry id. No server-side replay buffer — the " +
                    "REST endpoint is the source of truth for history."
    )
    public SseEmitter streamOrderTimeline(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID orderId,
            HttpServletResponse response) {
        orderService.assertCanAccessOrderTimeline(orderId, principal);
        disableProxyBuffering(response);
        log.info("Timeline SSE subscribe: order {}", orderId);
        return timelineStream.subscribe(orderId, CONNECTION_TIMEOUT_MILLIS);
    }
}
