package com.qicard.docstore.modules.support.entity;

import com.qicard.docstore.common.base.BaseEntity;import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.orders.entity.Order;
import com.qicard.docstore.modules.support.enums.TicketPriority;
import com.qicard.docstore.modules.support.enums.TicketStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "support_tickets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class SupportTicket extends BaseEntity {

    /** Customer (doctor/pharmacist) who raised the ticket. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** Optional — ticket may relate to a specific order. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    /**
     * Ticket category (e.g. 'MISSING_ITEM', 'WRONG_PRODUCT', 'PAYMENT_ISSUE').
     * Validated at the service layer; kept as String for flexibility.
     */
    @Column(name = "category", nullable = false)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private TicketStatus status = TicketStatus.OPEN;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false)
    @Builder.Default
    private TicketPriority priority = TicketPriority.MEDIUM;

    /** Support agent currently handling this ticket. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_to")
    private User assignedTo;

    /** SLA deadline — a scheduler can alert when this is approaching. */
    @Column(name = "sla_due_at")
    private OffsetDateTime slaDueAt;

    /** The raiser's problem description — set once, at creation. */
    @Column(name = "complaint_body", nullable = false, columnDefinition = "TEXT")
    private String complaintBody;

    /**
     * Staff's single reply. Null until a staff member replies; posting one is the
     * only way a ticket closes — there is no back-and-forth thread (see
     * SupportTicketService.replyAndClose).
     */
    @Column(name = "reply_body", columnDefinition = "TEXT")
    private String replyBody;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replied_by")
    private User repliedBy;

    @Column(name = "replied_at")
    private OffsetDateTime repliedAt;

    // ── Relationships ──────────────────────────────────────────

    @OneToMany(mappedBy = "ticket", cascade = CascadeType.ALL,
               orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<TicketAdjustment> adjustments = new ArrayList<>();
}
