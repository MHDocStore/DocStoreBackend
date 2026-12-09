package com.qicard.docstore.modules.notifications.dto.response;

import lombok.Builder;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/** Title/body are already resolved to the caller's `lang` — see NotificationService. */
@Builder
public record NotificationResponse(
        UUID id,
        String type,
        String title,
        String body,
        Map<String, Object> data,
        boolean read,
        OffsetDateTime createdAt
) {}
