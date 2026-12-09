package com.qicard.docstore.modules.support.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Assign a ticket to a staff member. Omit assigneeId to self-assign.")
public class AssignTicketRequest {

    private UUID assigneeId;
}
