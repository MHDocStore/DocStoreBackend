package com.qicard.docstore.modules.support.dto.request;

import com.qicard.docstore.modules.support.enums.TicketPriority;
import com.qicard.docstore.modules.support.enums.TicketStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Staff ticket queue filter criteria")
public class TicketFilterRequest {

    private List<TicketStatus> statuses;

    private TicketPriority priority;

    @Schema(description = "Only tickets with no assignee")
    @Builder.Default
    private boolean unassignedOnly = false;

    @Schema(description = "Only tickets assigned to the caller")
    @Builder.Default
    private boolean assignedToMe = false;

    @Schema(description = "Free-text search over the raiser's OR the assignee's full name")
    private String searchTerm;
}
