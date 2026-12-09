package com.qicard.docstore.modules.support.enums;

/**
 * Three states only, driven purely by staff action (never by the raiser):
 *   OPEN        — not assigned yet, or assigned but staff hasn't replied yet.
 *   IN_PROGRESS — a staff member has posted at least one non-internal reply.
 *   CLOSED      — a staff member marked it resolved/closed.
 */
public enum TicketStatus {
    OPEN,
    IN_PROGRESS,
    CLOSED
}
