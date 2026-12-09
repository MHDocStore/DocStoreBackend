package com.qicard.docstore.modules.auth.dto.response;

import com.qicard.docstore.modules.users.enums.UserStatus;

import java.util.Set;
import java.util.UUID;

/** Non-secret identity and current permissions for restoring a browser session. */
public record CurrentSessionResponse(
        UUID userId,
        UUID merchantId,
        String role,
        UserStatus userStatus,
        String displayName,
        Set<String> grantedFeatures,
        boolean rememberMe) {
}
