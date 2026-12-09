package com.qicard.docstore.modules.auth.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.modules.users.entity.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "sessions",
        indexes = {
                @Index(name = "idx_sessions_user_id",   columnList = "user_id"),
                // Hash lookups on refresh — must be fast
                @Index(name = "idx_sessions_token_hash", columnList = "refresh_token_hash")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
@AllArgsConstructor
public class Session extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    // SHA-256 hash of the refresh token — raw token is NEVER stored
    @Column(name = "refresh_token_hash", nullable = false, length = 255)
    private String refreshTokenHash;

    // Optional: fingerprint for suspicious-login detection
    @Column(name = "device_id", length = 255)
    private String deviceId;

    @Column(name = "user_agent", length = 512)
    private String userAgent;

    // 14-day sliding window, extended on each successful refresh
    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    // True once the session is explicitly revoked (logout or admin action)
    @Column(name = "revoked", nullable = false)
    @Builder.Default
    private boolean revoked = false;

    // In Session.java — add this one field
    @Column(name = "merchant_id")   // nullable — only set for MERCHANT role
    private UUID merchantId;

    public boolean isExpired() {
        return OffsetDateTime.now().isAfter(expiresAt);
    }

    public boolean isValid() {
        return !revoked && !isExpired();
    }

    public void revoke() {
        this.revoked = true;
    }

    public void extend(OffsetDateTime newExpiry) {
        this.expiresAt = newExpiry;
    }
}