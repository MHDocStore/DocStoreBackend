package com.qicard.docstore.modules.streaming.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-process SSE hub for a single order's timeline feed.
 *
 * <p>Separate from {@link DashboardEventBus} on purpose: the dashboard bus is scoped by
 * {@code merchantId} and drives the merchant/admin order+stock dashboards, whereas the timeline
 * feed is scoped by {@code orderId} and drives the order-detail page (doctor, merchant, or admin
 * all watching one order). Keeping them apart avoids entangling two different scoping models in a
 * single shared buffer.
 *
 * <p><b>No replay buffer here.</b> The timeline is persisted and fully readable via
 * {@code GET /api/v1/orders/{orderId}/timeline}. The intended client flow is: open the stream,
 * then fetch the REST snapshot, and de-duplicate by {@code TimelineEntry.id}. That makes the DB the
 * single source of truth for history and keeps this class to just live fan-out.
 *
 * <p>Single-instance only — subscriber lists live in this JVM's heap. Running multiple instances
 * behind a load balancer would need a shared broker (e.g. Redis pub/sub) to fan {@link #publish}
 * across instances. Same caveat as {@link DashboardEventBus}; out of scope for now.
 */
@Slf4j
@Service
public class OrderTimelineStream {

    /** SSE event name clients listen for. */
    public static final String EVENT_NAME = "order.timeline_appended";

    /** Sent once per subscription so the client can tell "connected" apart from "nothing happened yet". */
    private static final String CONNECTED_EVENT = "stream.connected";

    // Keep-alive interval — see DashboardEventBus.HEARTBEAT_MILLIS for why this has to be short.
    private static final long HEARTBEAT_MILLIS = 20_000L;

    private final ObjectMapper objectMapper;

    private final Map<UUID, List<SseEmitter>> orderSubscribers = new ConcurrentHashMap<>();

    // Monotonic id purely so each SSE frame carries an id; not used for server-side replay.
    private final AtomicLong eventIdSequence = new AtomicLong(0);

    public OrderTimelineStream(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Subscribe to live timeline appends for a single order.
     *
     * @param orderId       the order to watch
     * @param timeoutMillis emitter timeout; the client is expected to reconnect
     */
    public SseEmitter subscribe(UUID orderId, long timeoutMillis) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        List<SseEmitter> list = orderSubscribers.computeIfAbsent(orderId, k -> new CopyOnWriteArrayList<>());
        list.add(emitter);
        registerCleanup(orderId, emitter, list);
        sendHandshake(emitter, orderId);
        log.info("Timeline SSE subscribe: order {} -> {} subscriber(s)", orderId, list.size());
        return emitter;
    }

    /**
     * Write one frame immediately so the HTTP response head reaches the client on subscribe.
     *
     * <p>Spring only commits an {@link SseEmitter} response on the first send, so a client watching
     * an order where nothing is happening would otherwise receive no headers at all and sit in
     * CONNECTING until it times out. Carries no {@code id:} — it is not part of the event sequence.
     */
    private void sendHandshake(SseEmitter emitter, UUID orderId) {
        try {
            emitter.send(SseEmitter.event()
                    .name(CONNECTED_EVENT)
                    .data(Map.of("orderId", orderId), MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException e) {
            emitter.completeWithError(e);
        }
    }

    /**
     * Keep idle subscriptions alive and reap dead ones — SSE comments, invisible to client code.
     * See {@code DashboardEventBus.heartbeat()}; an order-detail page is typically idle for long
     * stretches, so this stream needs it even more than the dashboard feed does.
     */
    @Scheduled(fixedRate = HEARTBEAT_MILLIS)
    void heartbeat() {
        for (List<SseEmitter> list : orderSubscribers.values()) {
            for (SseEmitter emitter : list) {
                try {
                    emitter.send(SseEmitter.event().comment("hb"));
                } catch (IOException | IllegalStateException e) {
                    emitter.completeWithError(e);
                }
            }
        }
    }

    private void registerCleanup(UUID orderId, SseEmitter emitter, List<SseEmitter> list) {
        Runnable remove = () -> {
            list.remove(emitter);
            // Drop the bucket when the last subscriber for this order disconnects.
            orderSubscribers.computeIfPresent(orderId, (k, v) -> v.isEmpty() ? null : v);
        };
        emitter.onCompletion(remove);
        emitter.onTimeout(() -> {
            remove.run();
            emitter.complete();
        });
        emitter.onError(e -> remove.run());
    }

    /**
     * Push a newly-appended timeline entry to everyone watching this order.
     *
     * @param orderId the order the entry belongs to
     * @param entry   the mapped {@code OrderResponse.TimelineEntry} (same shape as REST/order views)
     */
    public void publish(UUID orderId, Object entry) {
        List<SseEmitter> list = orderSubscribers.get(orderId);
        if (list == null || list.isEmpty()) {
            return; // nobody watching this order — nothing to do
        }
        try {
            String json = objectMapper.writeValueAsString(entry);
            String id = String.valueOf(eventIdSequence.incrementAndGet());
            log.info("Publishing '{}' id={} for order {} -> {} subscriber(s)",
                    EVENT_NAME, id, orderId, list.size());
            for (SseEmitter emitter : list) {
                sendTo(emitter, id, json);
            }
        } catch (Exception e) {
            log.warn("Failed to publish timeline entry for order {}: {}", orderId, e.getMessage());
        }
    }

    private void sendTo(SseEmitter emitter, String id, String json) {
        try {
            emitter.send(SseEmitter.event()
                    .id(id)
                    .name(EVENT_NAME)
                    .data(json, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException e) {
            emitter.completeWithError(e);
        }
    }
}
