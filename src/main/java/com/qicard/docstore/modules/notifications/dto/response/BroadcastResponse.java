package com.qicard.docstore.modules.notifications.dto.response;

import lombok.Builder;

import java.time.OffsetDateTime;
import java.util.UUID;

@Builder
public record BroadcastResponse(
        UUID id,
        String title,
        String body,
        String sentByName,
        int recipientCount,
        OffsetDateTime createdAt
) {}
