package com.qicard.docstore.modules.support.dto.response;

import com.qicard.docstore.modules.support.enums.TicketPriority;
import com.qicard.docstore.modules.support.enums.TicketStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * A ticket is exactly two pieces of text: the raiser's complaint (set at creation) and staff's
 * single reply (set once, which also closes the ticket) — no message thread. Same shape for the
 * list and detail endpoints.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TicketResponse {

    private UUID id;
    private String category;
    private TicketStatus status;
    private TicketPriority priority;

    private UUID orderId;

    private UUID raiserId;
    private String raiserName;
    private String raiserPhone;

    private UUID assignedToId;
    private String assignedToName;

    private OffsetDateTime slaDueAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    private String complaintBody;

    private String replyBody;
    private UUID repliedById;
    private String repliedByName;
    private OffsetDateTime repliedAt;
}
