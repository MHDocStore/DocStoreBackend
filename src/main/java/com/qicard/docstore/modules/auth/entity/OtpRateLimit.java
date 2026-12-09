package com.qicard.docstore.modules.auth.entity;

import com.qicard.docstore.common.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Atomic OTP rate-limit counter. No soft delete — rows are either live or expired.
 */
@Entity
@Table(
    name = "otp_rate_limits",
    uniqueConstraints = @UniqueConstraint(name = "idx_otp_rate_limits_phone", columnNames = "phone")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OtpRateLimit extends BaseEntity {

    @Column(name = "phone", nullable = false, unique = true)
    private String phone;

    @Column(name = "attempt_count", nullable = false)
    @Builder.Default
    private int attemptCount = 1;

    @Column(name = "window_start", nullable = false)
    private OffsetDateTime windowStart;

    @Column(name = "locked_until")
    private OffsetDateTime lockedUntil;

    public boolean isLocked() {
        return lockedUntil != null && OffsetDateTime.now().isBefore(lockedUntil);
    }
}
