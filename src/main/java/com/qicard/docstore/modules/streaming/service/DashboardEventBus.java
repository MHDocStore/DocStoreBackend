package com.qicard.docstore.modules.streaming.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qicard.docstore.modules.catalog.dto.response.ProductResponse;
import com.qicard.docstore.modules.catalog.entity.Product;
import com.qicard.docstore.modules.catalog.entity.ProductUnit;
import com.qicard.docstore.modules.orders.dto.response.OrderResponse;
import com.qicard.docstore.modules.orders.enums.OrderItemStatus;
import com.qicard.docstore.modules.users.dto.response.MerchantDocumentResponse;
import com.qicard.docstore.modules.users.entity.Merchant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-process hub for the dashboard SSE feature.
 *
 * Scope is always resolved server-side (never trusted from the client):
 * merchants are only ever registered under their own merchantId list, and every
 * published event fans out to that merchant's subscribers AND the global/admin
 * subscriber list, so admin/staff clients see everything with the merchantId
 * attached to each event for attribution.
 *
 * Single-instance only: subscriber lists and the replay buffer live in this
 * JVM's heap. If the app is ever run with multiple instances behind a load
 * balancer, events published on instance A will not reach a client connected
 * to instance B — that would need a shared broker (e.g. Redis pub/sub) to
 * fan out publish() calls across instances. Out of scope for now.
 */
@Slf4j
@Service
public class DashboardEventBus {

    // How much event history we keep around for Last-Event-ID replay on reconnect.
    private static final int  MAX_BUFFERED_EVENTS = 2000;
    private static final long BUFFER_TTL_MILLIS    = 10 * 60 * 1000L; // 10 minutes

    /** Sent once per subscription so the client can tell "connected" apart from "nothing happened yet". */
    private static final String CONNECTED_EVENT = "stream.connected";

    // Keep-alive interval. Must stay well under the idle timeout of anything between us and the
    // client (Railway's edge proxy drops idle connections after ~60s).
    private static final long HEARTBEAT_MILLIS = 20_000L;

    private final ObjectMapper objectMapper;

    private final Map<UUID, List<SseEmitter>> merchantSubscribers = new ConcurrentHashMap<>();
    private final List<SseEmitter> globalSubscribers = new CopyOnWriteArrayList<>();

    private final AtomicLong eventIdSequence = new AtomicLong(0);
    private final ConcurrentLinkedDeque<BufferedEvent> recentEvents = new ConcurrentLinkedDeque<>();

    public DashboardEventBus(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    private record BufferedEvent(long id, String name, UUID merchantId, String json, long timestampMillis) {}

    // -------------------------------------------------------------------------
    // Subscription
    // -------------------------------------------------------------------------

    /** MERCHANT-scoped subscription — only events published for this merchantId are delivered. */
    public SseEmitter subscribeMerchant(UUID merchantId, Long lastEventId, long timeoutMillis) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        List<SseEmitter> list = merchantSubscribers.computeIfAbsent(merchantId, k -> new CopyOnWriteArrayList<>());
        list.add(emitter);
        registerCleanup(emitter, list, () -> merchantSubscribers.computeIfPresent(merchantId, (k, v) -> v.isEmpty() ? null : v));
        if (sendHandshake(emitter, merchantId)) {
            replayMissed(emitter, lastEventId, merchantId);
        }
        return emitter;
    }

    /** Global/admin subscription — receives events for every merchant. */
    public SseEmitter subscribeGlobal(Long lastEventId, long timeoutMillis) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        globalSubscribers.add(emitter);
        registerCleanup(emitter, globalSubscribers, () -> { });
        if (sendHandshake(emitter, null)) {
            replayMissed(emitter, lastEventId, null);
        }
        return emitter;
    }

    /**
     * Write one frame immediately so the HTTP response head reaches the client on subscribe.
     *
     * <p>Spring only commits an {@link SseEmitter} response when something is first sent on it, so
     * without this a client that connects while the shop is quiet receives <em>no status line and no
     * headers at all</em> — {@code EventSource} stays in CONNECTING and never fires {@code onopen},
     * and stricter clients (Dio, Postman, curl) just sit there until they time out. That makes the
     * feed look broken on a quiet instance and fine on a busy one, which is exactly the symptom.
     *
     * <p>Deliberately carries no {@code id:} — the handshake must not move the client's
     * Last-Event-ID cursor, which belongs to the real event sequence used by {@link #replayMissed}.
     *
     * @return {@code false} if the client had already gone away (the emitter is completed here)
     */
    private boolean sendHandshake(SseEmitter emitter, UUID merchantId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("scope", merchantId == null ? "global" : "merchant");
        payload.put("merchantId", merchantId);
        try {
            emitter.send(SseEmitter.event()
                    .name(CONNECTED_EVENT)
                    .data(payload, MediaType.APPLICATION_JSON));
            return true;
        } catch (IOException | IllegalStateException e) {
            emitter.completeWithError(e);
            return false;
        }
    }

    /**
     * Keep idle subscriptions alive and reap dead ones.
     *
     * <p>Sends an SSE comment (ignored by {@code EventSource}, invisible to client code) to every
     * subscriber. Without traffic, proxies between the client and this instance close the connection
     * as idle and the client only finds out on its next reconnect attempt; the write also fails fast
     * for clients that have already disappeared, so {@code registerCleanup} can drop them.
     */
    @Scheduled(fixedRate = HEARTBEAT_MILLIS)
    void heartbeat() {
        for (List<SseEmitter> list : merchantSubscribers.values()) {
            for (SseEmitter emitter : list) sendHeartbeat(emitter);
        }
        for (SseEmitter emitter : globalSubscribers) sendHeartbeat(emitter);
    }

    private void sendHeartbeat(SseEmitter emitter) {
        try {
            emitter.send(SseEmitter.event().comment("hb"));
        } catch (IOException | IllegalStateException e) {
            emitter.completeWithError(e);
        }
    }

    private void registerCleanup(SseEmitter emitter, List<SseEmitter> list, Runnable afterRemove) {
        Runnable remove = () -> {
            list.remove(emitter);
            afterRemove.run();
        };
        emitter.onCompletion(remove);
        emitter.onTimeout(() -> {
            remove.run();
            emitter.complete();
        });
        emitter.onError(e -> remove.run());
    }

    private void replayMissed(SseEmitter emitter, Long lastEventId, UUID scopeMerchantId) {
        if (lastEventId == null) return;

        List<BufferedEvent> toReplay = new ArrayList<>();
        for (BufferedEvent event : recentEvents) {
            boolean inScope = scopeMerchantId == null || scopeMerchantId.equals(event.merchantId());
            if (event.id() > lastEventId && inScope) {
                toReplay.add(event);
            }
        }
        toReplay.sort(Comparator.comparingLong(BufferedEvent::id));
        for (BufferedEvent event : toReplay) {
            sendTo(emitter, event);
        }
    }

    // -------------------------------------------------------------------------
    // Publishing — low-level
    // -------------------------------------------------------------------------

    public void publish(String eventName, UUID merchantId, Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            BufferedEvent event = new BufferedEvent(
                    eventIdSequence.incrementAndGet(), eventName, merchantId, json, System.currentTimeMillis());
            buffer(event);

            List<SseEmitter> merchantList = merchantSubscribers.get(merchantId);
            log.info("Publishing '{}' id={} for merchant {} -> {} merchant-scoped subscriber(s), {} global subscriber(s)",
                    eventName, event.id(), merchantId,
                    merchantList == null ? 0 : merchantList.size(), globalSubscribers.size());
            if (merchantList != null) {
                for (SseEmitter emitter : merchantList) sendTo(emitter, event);
            }
            for (SseEmitter emitter : globalSubscribers) sendTo(emitter, event);
        } catch (Exception e) {
            log.warn("Failed to publish dashboard event '{}' for merchant {}: {}", eventName, merchantId, e.getMessage());
        }
    }

    private void buffer(BufferedEvent event) {
        recentEvents.addLast(event);
        long cutoff = System.currentTimeMillis() - BUFFER_TTL_MILLIS;
        while (recentEvents.size() > MAX_BUFFERED_EVENTS
                || (recentEvents.peekFirst() != null && recentEvents.peekFirst().timestampMillis() < cutoff)) {
            recentEvents.pollFirst();
        }
    }

    private void sendTo(SseEmitter emitter, BufferedEvent event) {
        try {
            emitter.send(SseEmitter.event()
                    .id(String.valueOf(event.id()))
                    .name(event.name())
                    .data(event.json(), MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException e) {
            emitter.completeWithError(e);
        }
    }

    // -------------------------------------------------------------------------
    // Publishing — domain convenience methods (keep payload shape in one place)
    // -------------------------------------------------------------------------

    /**
     * @param order the merchant-scoped order view (see {@code OrderMapper.toMerchantOrderResponse}) —
     *              same shape the merchant already gets from GET /orders/merchant, so the client
     *              can reuse its existing order-row rendering with no separate DTO to maintain.
     */
    public void publishOrderCreated(UUID merchantId, OrderResponse order) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("merchantId", merchantId);
        payload.put("order", order);
        publish("order.created", merchantId, payload);
    }

    /**
     * @param order same merchant-scoped shape as {@link #publishOrderCreated}; {@code itemId} and
     *              {@code newStatus} are kept alongside it so the client doesn't have to diff the
     *              order's item list to find what just changed.
     */
    public void publishOrderStatusChanged(UUID merchantId, UUID itemId, OrderItemStatus newStatus, OrderResponse order) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("merchantId", merchantId);
        payload.put("itemId", itemId);
        payload.put("newStatus", newStatus.name());
        payload.put("order", order);
        publish("order.status_changed", merchantId, payload);
    }

    /**
     * Push a single newly-appended order-timeline entry onto the dashboard stream.
     *
     * <p>Fans out to every subscriber of each participating merchant (the merchants who have items in
     * the order) AND to the global/admin subscribers — but delivers to each emitter at most once, so
     * an admin watching the global feed never sees N copies of one entry just because the order spans
     * N merchants. Delivered under the same {@code order.timeline_appended} event name the per-order
     * stream uses, so the client renders both identically.
     *
     * <p>Deliberately NOT buffered for Last-Event-ID replay: the timeline is persisted and the client
     * re-fetches the REST snapshot ({@code GET /orders/timeline}) on (re)connect to close any gap.
     *
     * @param merchantIds merchants participating in the order (may be empty → global-only delivery)
     * @param entry       the mapped {@code OrderResponse.TimelineEntry} (carries orderId/orderKey)
     */
    public void publishTimelineAppended(java.util.Collection<UUID> merchantIds, Object entry) {
        try {
            String json = objectMapper.writeValueAsString(entry);
            long id = eventIdSequence.incrementAndGet();

            // Dedupe emitters: a merchant list and the global list are disjoint by construction, but a
            // client could in principle appear once per structure — track what we've sent to.
            java.util.Set<SseEmitter> delivered = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

            if (merchantIds != null) {
                for (UUID merchantId : merchantIds) {
                    List<SseEmitter> list = merchantSubscribers.get(merchantId);
                    if (list == null) continue;
                    for (SseEmitter emitter : list) {
                        if (delivered.add(emitter)) sendTimelineTo(emitter, id, json);
                    }
                }
            }
            for (SseEmitter emitter : globalSubscribers) {
                if (delivered.add(emitter)) sendTimelineTo(emitter, id, json);
            }

            log.info("Publishing '{}' id={} timeline entry -> {} emitter(s) across {} merchant(s) + global",
                    OrderTimelineStream.EVENT_NAME, id, delivered.size(),
                    merchantIds == null ? 0 : merchantIds.size());
        } catch (Exception e) {
            log.warn("Failed to publish timeline entry to dashboard feed: {}", e.getMessage());
        }
    }

    private void sendTimelineTo(SseEmitter emitter, long id, String json) {
        try {
            emitter.send(SseEmitter.event()
                    .id(String.valueOf(id))
                    .name(OrderTimelineStream.EVENT_NAME)
                    .data(json, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException e) {
            emitter.completeWithError(e);
        }
    }

    /**
     * @param merchantId null for a non-merchant raiser (e.g. a doctor) — the event still reaches
     *                   every global/staff subscriber, it just has no merchant-scoped fan-out.
     * @param ticket     the mapped ticket (list-row shape is fine — clients refetch detail on open)
     */
    public void publishTicketCreated(UUID merchantId, Object ticket) {
        publish("ticket.created", merchantId, ticketPayload(merchantId, ticket));
    }

    /** Covers both an assign (OPEN → IN_PROGRESS) and a reply (→ CLOSED). */
    public void publishTicketStatusChanged(UUID merchantId, Object ticket) {
        publish("ticket.status_changed", merchantId, ticketPayload(merchantId, ticket));
    }

    /** Same envelope shape as the order.* events — {merchantId, ticket} — so clients can reuse
     *  the same "is this event for my scope" check they already apply to order events. */
    private Map<String, Object> ticketPayload(UUID merchantId, Object ticket) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("merchantId", merchantId);
        payload.put("ticket", ticket);
        return payload;
    }

    /**
     * A merchant (re)submitted a product for review — new product, or an edit to a
     * LIVE/REJECTED one that bounced it back to PENDING_REVIEW. Fans out to the
     * global/admin feed only via the merchantId-scoped publish() below (merchants
     * don't need to know about their own submission going out; they already know
     * they just submitted it).
     *
     * @param product the mapped product (PENDING_REVIEW), same shape the admin
     *                products queue already renders.
     */
    public void publishProductSubmitted(UUID merchantId, ProductResponse product) {
        publish("product.submitted", merchantId, productPayload(merchantId, product));
    }

    /**
     * Admin/support approved or rejected a merchant's pending product. Delivered
     * to that merchant's own subscribers (and the global feed, for attribution)
     * so the merchant's Products tab can flag the review result.
     */
    public void publishProductReviewed(UUID merchantId, ProductResponse product) {
        publish("product.reviewed", merchantId, productPayload(merchantId, product));
    }

    private Map<String, Object> productPayload(UUID merchantId, ProductResponse product) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("merchantId", merchantId);
        payload.put("product", product);
        return payload;
    }

    /**
     * A merchant attached a new document (e.g. KYC paperwork) — starts PENDING,
     * invisible to DOCTOR until reviewed. Flags the admin KYC review queue.
     */
    public void publishDocumentSubmitted(UUID merchantId, MerchantDocumentResponse document) {
        publish("document.submitted", merchantId, documentPayload(merchantId, document));
    }

    /**
     * Admin approved or rejected a merchant's pending document. Delivered to that
     * merchant's own subscribers (and the global feed, for attribution).
     */
    public void publishDocumentReviewed(UUID merchantId, MerchantDocumentResponse document) {
        publish("document.reviewed", merchantId, documentPayload(merchantId, document));
    }

    private Map<String, Object> documentPayload(UUID merchantId, MerchantDocumentResponse document) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("merchantId", merchantId);
        payload.put("document", document);
        return payload;
    }

    public void publishStockChanged(ProductUnit unit) {
        Product product = unit.getProduct();
        Merchant merchant = product.getMerchant();
        int newStock = unit.getQuantityInStock();
        int threshold = merchant.getDefaultLowStockThreshold();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("merchantId", merchant.getId());
        payload.put("productId", product.getId());
        payload.put("productUnitId", unit.getId());
        payload.put("newStock", newStock);
        payload.put("lowStockThreshold", threshold);
        payload.put("isOutOfStock", newStock <= 0);

        publish("product.stock_changed", merchant.getId(), payload);
    }
}
