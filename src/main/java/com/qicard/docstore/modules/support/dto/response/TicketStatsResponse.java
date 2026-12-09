package com.qicard.docstore.modules.support.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TicketStatsResponse {

    private long open;
    private long inProgress;
    private long closed;
    private long assignedToMe;
}
