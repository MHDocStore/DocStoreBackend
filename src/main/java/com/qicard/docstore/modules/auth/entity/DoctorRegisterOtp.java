package com.qicard.docstore.modules.auth.entity;

import com.qicard.docstore.common.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;

@Entity
@Table(
        name = "doctor_register_otps",
        indexes = {
                @Index(name = "idx_doctor_register_otp_phone", columnList = "phone"),
                @Index(name = "idx_doctor_register_otp_session", columnList = "session_token_hash")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DoctorRegisterOtp extends BaseEntity {

    @Column(name = "phone", nullable = false)
    private String phone;

    @Column(name = "otp_hash", nullable = false)
    private String otpHash;

    @Column(name = "session_token_hash", nullable = false, unique = true)
    private String sessionTokenHash;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    @Column(name = "used", nullable = false)
    @Builder.Default
    private boolean used = false;


    // =========================
    // Business Logic Helpers
    // =========================

    public boolean isExpired() {
        return OffsetDateTime.now().isAfter(expiresAt);
    }

    public boolean isValid() {
        return !used && !isExpired();
    }
}