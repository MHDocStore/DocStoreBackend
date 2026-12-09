package com.qicard.docstore.modules.users.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.enums.KycStatus;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.users.dto.request.CreateMerchantRequest;
import com.qicard.docstore.modules.users.dto.request.ReviewMerchantEditRequestRequest;
import com.qicard.docstore.modules.users.dto.request.UpdateMerchantRequest;
import com.qicard.docstore.modules.users.dto.response.MerchantEditRequestResponse;
import com.qicard.docstore.modules.users.dto.response.MerchantResponse;
import com.qicard.docstore.modules.users.dto.response.SpecialityResponseDTO;
import com.qicard.docstore.modules.users.entity.*;
import com.qicard.docstore.modules.users.enums.MerchantEditRequestStatus;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.enums.UserStatus;
import com.qicard.docstore.modules.users.mapper.MerchantMapper;
import com.qicard.docstore.modules.users.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class MerchantService {

    private final UserRepository            userRepository;
    private final UserProfileRepository     userProfileRepository;
    private final MerchantRepository        merchantRepository;
    private final MerchantContactRepository merchantContactRepository;
    private final MerchantEditRequestRepository merchantEditRequestRepository;
    private final MerchantMapper            merchantMapper;
    private final PasswordEncoder           passwordEncoder;
    private final SpecialityRepository specialityRepository;
    private final ObjectMapper objectMapper;

    // ── CREATE ────────────────────────────────────────────────────────────────

    @Transactional
    public MerchantResponse create(CreateMerchantRequest req) {

        // Duplicate checks
        if (userRepository.existsByEmail(req.getEmail())) {
            log.warn("Merchant create rejected: email already registered ({})", req.getEmail());
            throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.EMAIL_ALREADY_REGISTERED,
                    "A user with this email already exists.");
        }
        if (userRepository.existsByPhone(req.getPhone())) {
            log.warn("Merchant create rejected: phone already registered ({})", req.getPhone());
            throw new DocStoreException(HttpStatus.CONFLICT,ApiErrorCodes.PHONE_ALREADY_REGISTERED,
                    "A user with this phone already exists.");
        }
        if (merchantRepository.existsByIdmsAccountRef(req.getIdmsAccountRef())) {
            log.warn("Merchant create rejected: IDMS ref already registered ({})", req.getIdmsAccountRef());
            throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.IMDS_ALREADY_REGISTERED,
                    "This IDMS account reference is already registered.");
        }

        // Generate a temporary password — merchant must change it on first login
        String rawPassword    = generateTemporaryPassword();
        String hashedPassword = passwordEncoder.encode(rawPassword);

        // 1. User (auth record)
        User user = User.builder()
                .phone(req.getPhone())
                .email(req.getEmail())
                .passwordHash(hashedPassword)
                .role(UserRole.MERCHANT)
                .status(UserStatus.PENDING)          // Activated after KYC approval
                .passwordChangeRequired(true)
                .build();
        user = userRepository.save(user);

        // 2. UserProfile (display / personalisation data)
        UserProfile profile = UserProfile.builder()
                .user(user)
                .fullName(req.getOwnerFullName())
                .governorate(req.getGovernorate())
                .build();
        userProfileRepository.save(profile);

        // 3. Merchant (business record)
        Merchant merchant = Merchant.builder()
                .user(user)
                .storeName(req.getStoreName())
                .storeDescription(req.getStoreDescription())
                .idmsAccountRef(req.getIdmsAccountRef())
                .governorate(req.getGovernorate())
                .warehouseLat(req.getWarehouseLat())
                .warehouseLng(req.getWarehouseLng())
                .warehouseAddress(req.getWarehouseAddress())
                .operatingHours(req.getOperatingHours())
                .preparationHours(
                        req.getPreparationHours()  != null ? req.getPreparationHours()  : 24)
                .defaultLowStockThreshold(
                        req.getDefaultLowStockThreshold() != null ? req.getDefaultLowStockThreshold() : 10)
                .logoUrl(req.getLogoUrl())
                .build();
        merchant.createNow();
        merchant = merchantRepository.save(merchant);

        // 4. MerchantContact (public-facing contact info — optional at creation)
        if (req.getCustomerServicePhone() != null || req.getSalesEmail() != null) {
            MerchantContact contact = MerchantContact.builder()
                    .merchant(merchant)
                    .customerServicePhone(req.getCustomerServicePhone())
                    .salesEmail(req.getSalesEmail())
                    .build();
            merchantContactRepository.save(contact);
            merchant.setContact(contact);
        }

        // TODO: send rawPassword to merchant via WhatsApp (TwilioSmsService)

        log.info("Merchant created: merchant={} user={} store='{}' status=PENDING",
                merchant.getId(), user.getId(), merchant.getStoreName());
        return merchantMapper.toResponse(merchant, rawPassword);
    }

    // ── READ (single) ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public MerchantResponse getById(UUID merchantId) {
        Merchant merchant = findOrThrow(merchantId);
        MerchantResponse response = merchantMapper.toResponse(merchant);
        response.setPendingEditRequest(findPendingEditRequestResponse(merchantId));
        return response;
    }

    // ── READ (paginated list with optional filters) ───────────────────────────

    @Transactional(readOnly = true)
    public Page<MerchantResponse> getAll(
            KycStatus       kycStatus,
            String          governorate,
            Pageable        pageable
    ) {
        return merchantRepository
                .findAllFiltered(kycStatus, governorate, pageable)
                .map(merchantMapper::toResponse);
    }

    // ── UPDATE (immediate — ADMIN / SALES_REP only; see submitEditForReview for MERCHANT) ──

    @Transactional
    public MerchantResponse update(UUID merchantId, UpdateMerchantRequest req) {
        Merchant merchant = applyUpdate(findOrThrow(merchantId), req);
        log.info("Merchant updated directly: merchant={}", merchantId);
        MerchantResponse response = merchantMapper.toResponse(merchant);
        response.setPendingEditRequest(findPendingEditRequestResponse(merchantId));
        return response;
    }

    /** Applies a field diff straight onto the live entities. Shared by the immediate ADMIN/SALES_REP path and by approving a merchant's staged edit. */
    private Merchant applyUpdate(Merchant merchant, UpdateMerchantRequest req) {
        User        user    = merchant.getUser();
        UserProfile profile = user.getProfile();

        // Email uniqueness — ignore current user's own email
        if (req.getEmail() != null
                && !req.getEmail().equals(user.getEmail())
                && userRepository.existsByEmailAndIdNot(req.getEmail(), user.getId())) {
            throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.EMAIL_ALREADY_REGISTERED,
                    "A user with this email already exists.");
        }

        // Phone uniqueness — ignore current user's own phone
        if (req.getPhone() != null
                && !req.getPhone().equals(user.getPhone())
                && userRepository.existsByPhoneAndIdNot(req.getPhone(), user.getId())) {
            throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.PHONE_ALREADY_REGISTERED,
                    "A user with this phone already exists.");
        }


        // ── Apply User fields ─────────────────────────────────
        if (req.getEmail() != null)       user.setEmail(req.getEmail());
        if (req.getPhone() != null)       user.setPhone(req.getPhone());
        userRepository.save(user);

        // ── Apply UserProfile fields ──────────────────────────
        if (profile != null) {
            if (req.getOwnerFullName() != null) profile.setFullName(req.getOwnerFullName());
            if (req.getGovernorate()   != null) profile.setGovernorate(req.getGovernorate());
            userProfileRepository.save(profile);
        }

        // ── Apply Merchant fields ─────────────────────────────
        if (req.getStoreName()             != null) merchant.setStoreName(req.getStoreName());
        if (req.getStoreDescription()      != null) merchant.setStoreDescription(req.getStoreDescription());
        if (req.getGovernorate()           != null) merchant.setGovernorate(req.getGovernorate());
        if (req.getWarehouseLat()          != null) merchant.setWarehouseLat(req.getWarehouseLat());
        if (req.getWarehouseLng()          != null) merchant.setWarehouseLng(req.getWarehouseLng());
        if (req.getWarehouseAddress()      != null) merchant.setWarehouseAddress(req.getWarehouseAddress());
        if (req.getLogoUrl()      != null) merchant.setLogoUrl(req.getLogoUrl());
        if (req.getOperatingHours()        != null) merchant.setOperatingHours(req.getOperatingHours());
        if (req.getPreparationHours()      != null) merchant.setPreparationHours(req.getPreparationHours());
        if (req.getDefaultLowStockThreshold() != null)
            merchant.setDefaultLowStockThreshold(req.getDefaultLowStockThreshold());

        // ── Apply MerchantContact fields ──────────────────────
        if (req.getCustomerServicePhone() != null || req.getSalesEmail() != null) {
            MerchantContact contact = merchant.getContact();
            if (contact == null) {
                // Contact didn't exist yet — create it now
                contact = MerchantContact.builder()
                        .merchant(merchant)
                        .build();
            }
            if (req.getCustomerServicePhone() != null)
                contact.setCustomerServicePhone(req.getCustomerServicePhone());
            if (req.getSalesEmail() != null)
                contact.setSalesEmail(req.getSalesEmail());
            merchantContactRepository.save(contact);
            merchant.setContact(contact);
        }

        merchant.updateNow();
        return merchantRepository.save(merchant);
    }

    // ── SUBMIT self-service edit for review (MERCHANT only) ──────────────────

    /**
     * A MERCHANT-role caller's own PUT /merchants/{id} lands here instead of
     * applyUpdate — the live record is left untouched (so doctors and everyone
     * else keep seeing the current, approved values) and the diff is staged as
     * PENDING. Submitting again before a pending request is reviewed merges
     * into that same request rather than stacking a new one.
     */
    @Transactional
    public MerchantResponse submitEditForReview(UUID merchantId, UpdateMerchantRequest req, UUID submittedByUserId) {
        Merchant merchant = findOrThrow(merchantId);

        Map<String, Object> incoming = objectMapper.convertValue(req, new TypeReference<Map<String, Object>>() {});
        incoming.values().removeIf(v -> v == null);

        MerchantEditRequest editRequest = merchantEditRequestRepository
                .findByMerchantIdAndStatusAndDeletedAtIsNull(merchantId, MerchantEditRequestStatus.PENDING)
                .orElse(null);

        if (editRequest != null) {
            editRequest.getChanges().putAll(incoming);
            editRequest.updateNow();
        } else {
            User submittedBy = userRepository.findById(submittedByUserId)
                    .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND,
                            "Submitting user not found."));
            editRequest = MerchantEditRequest.builder()
                    .merchantId(merchantId)
                    .submittedBy(submittedBy)
                    .changes(incoming)
                    .status(MerchantEditRequestStatus.PENDING)
                    .build();
            editRequest.createNow();
        }
        merchantEditRequestRepository.save(editRequest);
        log.info("Merchant edit staged for review: merchant={} editRequest={} fields={} by user={}",
                merchantId, editRequest.getId(), editRequest.getChanges().keySet(), submittedByUserId);

        // Live record is unchanged — return it as-is, with the now-current pending request attached.
        MerchantResponse response = merchantMapper.toResponse(merchant);
        response.setPendingEditRequest(toEditRequestResponse(editRequest));
        return response;
    }

    // ── REVIEW self-service edit (ADMIN only) ─────────────────────────────────

    @Transactional
    public MerchantResponse reviewEditRequest(UUID merchantId, UUID requestId, ReviewMerchantEditRequestRequest req, UUID reviewerId) {
        if (req.getStatus() == MerchantEditRequestStatus.PENDING) {
            throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.BAD_REQUEST,
                    "status must be APPROVED or REJECTED.");
        }

        MerchantEditRequest editRequest = merchantEditRequestRepository
                .findByIdAndMerchantIdAndDeletedAtIsNull(requestId, merchantId)
                .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.MERCHANT_EDIT_REQUEST_NOT_FOUND,
                        "Edit request not found."));

        if (editRequest.getStatus() != MerchantEditRequestStatus.PENDING) {
            throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.MERCHANT_EDIT_REQUEST_ALREADY_REVIEWED,
                    "This edit request has already been reviewed.");
        }

        User reviewer = userRepository.findById(reviewerId)
                .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.USER_NOT_FOUND,
                        "Reviewer not found."));

        Merchant merchant = findOrThrow(merchantId);
        if (req.getStatus() == MerchantEditRequestStatus.APPROVED) {
            UpdateMerchantRequest changes = objectMapper.convertValue(editRequest.getChanges(), UpdateMerchantRequest.class);
            merchant = applyUpdate(merchant, changes);
        }

        editRequest.setStatus(req.getStatus());
        editRequest.setReviewedBy(reviewer);
        editRequest.setReviewNote(req.getReviewNote());
        editRequest.setReviewedAt(OffsetDateTime.now());
        merchantEditRequestRepository.save(editRequest);
        log.info("Merchant edit request reviewed: merchant={} editRequest={} decision={} reviewer={}",
                merchantId, requestId, req.getStatus(), reviewerId);

        MerchantResponse response = merchantMapper.toResponse(merchant);
        response.setPendingEditRequest(findPendingEditRequestResponse(merchantId));
        return response;
    }

    private MerchantEditRequestResponse findPendingEditRequestResponse(UUID merchantId) {
        return merchantEditRequestRepository
                .findByMerchantIdAndStatusAndDeletedAtIsNull(merchantId, MerchantEditRequestStatus.PENDING)
                .map(this::toEditRequestResponse)
                .orElse(null);
    }

    private MerchantEditRequestResponse toEditRequestResponse(MerchantEditRequest e) {
        return MerchantEditRequestResponse.builder()
                .id(e.getId())
                .merchantId(e.getMerchantId())
                .changes(e.getChanges())
                .status(e.getStatus())
                .submittedById(e.getSubmittedBy().getId())
                .submittedAt(e.getCreatedAt())
                .reviewedById(e.getReviewedBy() != null ? e.getReviewedBy().getId() : null)
                .reviewNote(e.getReviewNote())
                .reviewedAt(e.getReviewedAt())
                .build();
    }

    // ── DELETE (soft) ─────────────────────────────────────────────────────────

    @Transactional
    public void delete(UUID merchantId) {
        Merchant merchant = findOrThrow(merchantId);

        // Prevent double deletion
        if (merchant.getDeletedAt() != null) {
                throw new DocStoreException(
                    HttpStatus.NOT_FOUND,
                    ApiErrorCodes.MERCHANT_NOT_FOUND,
                    "Merchant not found.");
        }


        merchant.softDelete();

        // Save in a way that fails fast
        Merchant saved = merchantRepository.save(merchant);
        userRepository.save(saved.getUser());
        log.info("Merchant soft-deleted: merchant={}", merchantId);
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private Merchant findOrThrow(UUID merchantId) {
        return merchantRepository.findById(merchantId)
                .orElseThrow(() -> new DocStoreException(
                        HttpStatus.NOT_FOUND,
                        ApiErrorCodes.MERCHANT_NOT_FOUND,
                        "Merchant not found."));
    }

    // Generates a secure 12-character URL-safe random password
    private String generateTemporaryPassword() {
        byte[] bytes = new byte[9];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
