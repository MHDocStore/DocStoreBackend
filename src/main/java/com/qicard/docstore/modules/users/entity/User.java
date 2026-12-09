package com.qicard.docstore.modules.users.entity;

import com.qicard.docstore.common.base.BaseEntity;

import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.enums.UserStatus;
import com.qicard.docstore.modules.auth.entity.Session;
import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "users",
        indexes = {
                // phone/email are AES-256 encrypted — we index the raw column only for the
                @Index(name = "idx_users_role",         columnList = "role"),
                @Index(name = "idx_users_status",        columnList = "status"),
                @Index(name = "idx_users_deleted_at",    columnList = "deleted_at")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
@AllArgsConstructor
public class
User extends BaseEntity {

    // ── PII fields — stored AES-256 encrypted via pgcrypto in Flyway DDL ──────
    // The encryption/decryption happens at the DB layer (pgp_sym_encrypt / pgp_sym_decrypt).
    // JPA sees plain strings; the Flyway column definition uses bytea + stored generated column
    // trick or a view depending on chosen pgcrypto strategy. Annotated here for clarity.
    @Column(name = "phone", nullable = false, length = 255)
    private String phone; // stored encrypted

    @Column(name = "email", length = 255)
    private String email; // stored encrypted, nullable (doctors don't need email)

    // ── Auth ──────────────────────────────────────────────────────────────────

    // Password hash — only populated for staff roles (MERCHANT/FINANCE/SALES_REP/SUPPORT/ADMIN)
    // Doctors authenticate exclusively via Firebase OTP; they have no password.
    @Column(name = "password_hash", length = 255)
    private String passwordHash;

    @Column(name = "password_change_required", nullable = false)
    @Builder.Default
    private boolean passwordChangeRequired = false;

    // ── Role & lifecycle ──────────────────────────────────────────────────────
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 32)
    private UserRole role;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    @Builder.Default
    private UserStatus status = UserStatus.PENDING;

    // Legal: T&C acceptance timestamp is required for installment contract validity
    @Column(name = "terms_accepted_at")
    private OffsetDateTime termsAcceptedAt;

    // FCM push token — refreshed on login, cleaned up after 30 days of inactivity
    @Column(name = "fcm_token", length = 512)
    private String fcmToken;

    @Column(name = "fcm_token_updated_at")
    private OffsetDateTime fcmTokenUpdatedAt;

    // UI language ("ar" | "en") — captured from the `lang` header on every login/refresh
    // call (the same header the mobile app already sends on every request), so it stays
    // in sync with whatever language the app is actually running in without a dedicated
    // profile-settings round trip. Used to localize async push notifications, which have
    // no live request/header to read a language from.
    @Column(name = "preferred_language", length = 5, nullable = false)
    @Builder.Default
    private String preferredLanguage = "ar";

    // ── Relationships ─────────────────────────────────────────────────────────

    // Bidirectional 1:1 — profile is always loaded lazily; use UserProfile repository
    // when needed rather than always joining with User
    @OneToOne(
            mappedBy    = "user",
            cascade     = CascadeType.ALL,
            fetch       = FetchType.LAZY,
            optional    = true,
            orphanRemoval = true
    )
    private UserProfile profile;

    // Sessions are managed independently (auth module) — kept here only for cascade delete
//    @OneToMany(
//            mappedBy      = "user",
//            cascade       = CascadeType.ALL,
//            fetch         = FetchType.LAZY,
//            orphanRemoval = true
//    )
//    @Builder.Default
//    private List<Session> sessions = new ArrayList<>();

    // Addresses — only relevant for DOCTOR/PHARMACIST roles
    @OneToMany(
            mappedBy      = "user",
            cascade       = CascadeType.ALL,
            fetch         = FetchType.LAZY,
            orphanRemoval = true
    )
    @Builder.Default
    private List<Address> addresses = new ArrayList<>();

    // ── Convenience mutators ──────────────────────────────────────────────────

    public void acceptTerms() {
        this.termsAcceptedAt = OffsetDateTime.now();
    }

    public boolean hasAcceptedTerms() {
        return termsAcceptedAt != null;
    }

    public void activate() {
        this.status = UserStatus.ACTIVE;
        setDeletedAt(null); // reactivating a soft-deleted account must clear the tombstone too
    }

    public void deactivate() {
        this.status = UserStatus.SUSPENDED;
    }

    public void softDelete() {
        super.softDelete();
        this.status = UserStatus.DELETED;
    }

    public boolean isStaffRole() {
        return role == UserRole.FINANCE
                || role == UserRole.SALES_REP
                || role == UserRole.SUPPORT
                || role == UserRole.ADMIN
                || role == UserRole.MERCHANT;
    }

    public void updateFcmToken(String token) {
        this.fcmToken = token;
        this.fcmTokenUpdatedAt = OffsetDateTime.now();
    }

    public void updatePreferredLanguage(String lang) {
        if (lang != null && !lang.isBlank()) {
            // Defensive: a JSON-encoded caller ("\"en\"" instead of "en") would otherwise
            // silently store the literal quote characters — strip them rather than trust
            // every future caller to send a raw, unquoted value.
            this.preferredLanguage = lang.trim().replaceAll("^\"|\"$", "").toLowerCase();
        }
    }
}