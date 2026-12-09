package com.qicard.docstore.modules.users.dto.response;

import com.qicard.docstore.common.enums.KycStatus;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.users.enums.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@Schema(description = "Full merchant profile returned by the API")
public class MerchantResponse {

    // ── IDs ───────────────────────────────────────────────────
    @Schema(description = "Merchant record UUID")
    private UUID merchantId;

    @Schema(description = "Linked user account UUID")
    private UUID userId;

    // ── User / owner info ─────────────────────────────────────
    private String ownerFullName;
    private String email;
    private String phone;
//    private String specialityCode;
    private String governorate;
    private UserStatus userStatus;

    @Schema(description = "True if the merchant must change their password on next login")
    private boolean passwordChangeRequired;

    // ── Store info ────────────────────────────────────────────
    private String storeName;
    private String storeDescription;
    private String logoUrl;

    // ── Contact ───────────────────────────────────────────────
    private String customerServicePhone;
    private String salesEmail;

    // ── Payment / KYC ─────────────────────────────────────────
    private InstallmentType installmentType;
    private KycStatus kycStatus;

    @Schema(description = "IDMS = QiCard Identity Management System merchant reference. " +
            "Changes require an approved AdjustmentRequest.")
    private String idmsAccountRef;

    // ── Warehouse ─────────────────────────────────────────────
    private BigDecimal warehouseLat;
    private BigDecimal warehouseLng;
    private String warehouseAddress;

    // ── Operations ────────────────────────────────────────────
    private Map<String, Map<String, String>> operatingHours;
    private int preparationHours;
    private int defaultLowStockThreshold;

    // ── Timestamps ────────────────────────────────────────────
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    // ── Only present on creation ──────────────────────────────
    @Schema(description = "Temporary password — only returned once at creation. " +
            "Merchant must change it on first login. Null on all other responses.")
    private String temporaryPassword;

    @Schema(description = "The merchant's currently pending self-service edit, if any. " +
            "Null once it's been approved or rejected — the fields above always reflect " +
            "the live, approved record, never a pending change.")
    private MerchantEditRequestResponse pendingEditRequest;
}