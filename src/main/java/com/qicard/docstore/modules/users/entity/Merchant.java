package com.qicard.docstore.modules.users.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.common.enums.KycStatus;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Entity
@Table(
        name = "merchants",
        indexes = {
                @Index(name = "idx_merchants_user_id",    columnList = "user_id",    unique = true),
                @Index(name = "idx_merchants_kyc_status",  columnList = "kyc_status"),
                @Index(name = "idx_merchants_deleted_at",  columnList = "deleted_at")
        }
)
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
@AllArgsConstructor
public class Merchant extends BaseEntity {

    // ── Identity link ─────────────────────────────────────────────────────────
    // One User (role=MERCHANT) owns exactly one Merchant business record.
    // User handles auth; Merchant handles the business domain.
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    // ── Store info ────────────────────────────────────────────────────────────
    @Column(name = "store_name", nullable = false, length = 255)
    private String storeName;

    @Column(name = "store_description", columnDefinition = "TEXT")
    private String storeDescription;

    // Firebase Storage CDN URL for the store logo
    @Column(name = "logo_url", length = 512)
    private String logoUrl;

    // Live storefront photo captured by sales rep at time of visit
    @Column(name = "storefront_photo_url", length = 512)
    private String storefrontPhotoUrl;

    // ── KYC ───────────────────────────────────────────────────────────────────
    // Separate from User.onboardingState — merchant KYC has its own lifecycle
    // driven by document uploads and Support/Admin review.
    @Enumerated(EnumType.STRING)
    @Column(name = "kyc_status", nullable = false, length = 32)
    @Builder.Default
    private KycStatus kycStatus = KycStatus.UNSUBMITTED;

    // ── Payment / settlement type ─────────────────────────────────────────────
    // Set once by sales rep during onboarding — changes require adjustment request
//    @Enumerated(EnumType.STRING)
//    @Column(name = "installment_type", nullable = false, length = 16)
//    private InstallmentType installmentType;

    // IDMS = QiCard's Identity Management System internal merchant number.
    // Used for payment routing. Changes MUST go through adjustment_requests approval.
    // No setter exposed — only changed via AdjustmentApprovedEvent.
    @Column(name = "idms_account_ref", length = 128)
    private String idmsAccountRef;

    // ── Warehouse location ────────────────────────────────────────────────────
    // Courier picks up from here; shown on merchant dashboard map
    @Column(name = "warehouse_lat", precision = 10, scale = 7)
    private BigDecimal warehouseLat;

    @Column(name = "warehouse_lng", precision = 10, scale = 7)
    private BigDecimal warehouseLng;

    @Column(name = "warehouse_address", columnDefinition = "TEXT")
    private String warehouseAddress;

    @Column(name = "governorate", length = 128)
    private String governorate;

    // ── Operations ────────────────────────────────────────────────────────────
    // JSONB: { "sunday": {"open":"09:00","close":"18:00"}, ... }
    // Stored as Map<String, Map<String,String>> — Hibernate maps this to jsonb natively
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "operating_hours", columnDefinition = "jsonb")
    private Map<String, Map<String, String>> operatingHours;

    // Average preparation time in hours before order is READY_FOR_PICKUP
    @Column(name = "preparation_hours")
    @Builder.Default
    private int preparationHours = 24;

    // Low-stock FCM alerts threshold — merchant can configure per-product,
    // but this is the store-wide default
    @Column(name = "default_low_stock_threshold")
    @Builder.Default
    private int defaultLowStockThreshold = 10;

    // ── Relationships (owned by other modules — lazy, no cascade) ─────────────
    // Wallet is created by the wallet module when merchant is activated
    // FK stored here as a UUID column — we don't want a full @OneToOne to the
    // wallet module from here (breaks module boundaries). The wallet module
    // owns this relationship and queries by merchant_id.
    // Cross-module relations are intentionally kept as plain UUID references.

    // Contact info — public-facing, shown to doctors
    @OneToOne(
            mappedBy      = "merchant",
            cascade       = CascadeType.ALL,
            fetch         = FetchType.LAZY,
            orphanRemoval = true
    )
    private MerchantContact contact;


    @Column(name = "captains_phones", columnDefinition = "text[]")
    @JdbcTypeCode(SqlTypes.ARRAY)
    private List<String> captainsPhones;

    // ── Business logic helpers ────────────────────────────────────────────────
    // Helper methods to manage the relationship
    public void addCaptain(Captain captain) {
        if (this.captainsPhones == null) {
            this.captainsPhones = new ArrayList<>();
        }
        this.captainsPhones.add(captain.getPhone());
    }

    public void removeCaptain(Captain captain) {
        if (this.captainsPhones != null) {
            this.captainsPhones.remove(captain);
        }
    }

    public void removeAllCaptains() {
        if (this.captainsPhones != null) {
            this.captainsPhones.clear();
        }
    }

    public boolean hasCaptain(String captainPhone) {
        if(captainsPhones != null){
            return captainsPhones.contains(captainPhone);
        }
        return false;
    }
    public boolean isKycApproved() {
        return kycStatus == KycStatus.APPROVED;
    }

    // Called only via AdjustmentApprovedEvent — never directly from a controller
    public void applyIdmsChange(String newIdmsRef) {
        this.idmsAccountRef = newIdmsRef;
    }

    public void approveKyc() {
        this.kycStatus = KycStatus.APPROVED;
    }

    public void rejectKyc() {
        this.kycStatus = KycStatus.REJECTED;
    }

    public void activate() {
        this.user.activate();
    }

    public void deactivate() {
        this.user.deactivate();
    }

    public void softDelete() {
        this.user.softDelete();
    }


}