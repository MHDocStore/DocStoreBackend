package com.qicard.docstore.modules.orders.entity;

import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.orders.enums.ActorRole;
import com.qicard.docstore.modules.orders.enums.OrderStatus;
import com.qicard.docstore.modules.orders.enums.TimelineEventType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Immutable order status history — no updated_at, no deleted_at, no soft delete.
 * Append-only: never modify rows after insert.
 */
@Entity
@Table(name = "order_timeline")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderTimeline {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    /**
     * Machine-readable semantic type of this entry. Drives localized rendering on the client;
     * the {@link #note} stays an optional human remark (e.g. a cancellation reason).
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 40)
    private TimelineEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private OrderStatus status;

    @Column(name = "note", columnDefinition = "TEXT")
    private String note;

    /** The user (support agent, system, driver) who triggered this transition. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    private User actor;

    /** Role the actor acted as — lets the client attribute "doctor X" vs "merchant store Y". */
    @Enumerated(EnumType.STRING)
    @Column(name = "actor_role", length = 20)
    private ActorRole actorRole;

    /**
     * Denormalized display label captured at write time: store name for a merchant, full name for
     * a doctor/admin, captain name for a captain. Stored (rather than joined) because the timeline
     * is immutable and this keeps the streamed SSE payload self-contained with no lazy loading.
     */
    @Column(name = "actor_label")
    private String actorLabel;

    @CreationTimestamp
    @Column(name = "occurred_at", nullable = false, updatable = false)
    private OffsetDateTime occurredAt;
}
