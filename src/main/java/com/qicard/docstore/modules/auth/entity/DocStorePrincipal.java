package com.qicard.docstore.modules.auth.entity;

import com.qicard.docstore.modules.users.enums.UserRole;

import java.util.UUID;

/**
 * Parsed JWT principal — lives in SecurityContext for the duration of the request.
 * Populated by JwtAuthFilter after token verification.
 */

public record DocStorePrincipal(
        UUID userId,
        UserRole role,
        UUID merchantId,   // null for non-merchant roles
        com.qicard.docstore.modules.auth.service.AuthService.JwtScope scope) {
    @Override
    public UUID userId() {
        return userId;
    }

    @Override
    public UserRole role() {
        return role;
    }

    @Override
    public UUID merchantId() {
        return merchantId;
    }
}
