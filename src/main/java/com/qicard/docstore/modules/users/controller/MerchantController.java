package com.qicard.docstore.modules.users.controller;

import com.qicard.docstore.common.enums.KycStatus;
import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.users.dto.request.CreateMerchantRequest;
import com.qicard.docstore.modules.users.dto.request.ReviewMerchantEditRequestRequest;
import com.qicard.docstore.modules.users.dto.request.UpdateMerchantRequest;
import com.qicard.docstore.modules.users.dto.response.MerchantResponse;
//import com.qicard.docstore.modules.users.dto.response.MerchantSummaryResponse;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.service.MerchantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/merchants")
@RequiredArgsConstructor
@Tag(
        name        = "Merchants",
        description = "Merchant onboarding and management. " +
                "SALES_REP and ADMIN can create/update/delete. " +
                "MERCHANT can read their own record."
)
//@SecurityRequirement(nameEn = "bearerAuth")
public class MerchantController {

    private final MerchantService merchantService;

    // ── CREATE ────────────────────────────────────────────────────────────────

    @PostMapping("/create")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SALES_REP', 'ADMIN')")
    @Operation(
            summary     = "Onboard a new merchant",
            description = "Creates a User (role=MERCHANT) + UserProfile + Merchant + MerchantContact " +
                    "in one atomic transaction. A temporary password is generated and returned " +
                    "once — the merchant must change it on first login. " +
                    "Only SALES_REP and ADMIN can call this endpoint.",
            responses   = {
                    @ApiResponse(responseCode = "201", description = "Merchant created successfully"),
                    @ApiResponse(responseCode = "409", description = "Email, phone, or IDMS reference already taken"),
                    @ApiResponse(responseCode = "403", description = "Insufficient role")
            }
    )
    public MerchantResponse create(@Valid @RequestBody CreateMerchantRequest request) {
        return merchantService.create(request);
    }

    // ── READ (single) ─────────────────────────────────────────────────────────

    @GetMapping("/{merchantId}")
    @PreAuthorize("hasAnyRole('SALES_REP', 'ADMIN', 'SUPPORT', 'FINANCE') " +
            "or (hasRole('MERCHANT') and @merchantSecurity.isOwner(authentication, #merchantId))")
    @Operation(
            summary     = "Get merchant by ID",
            description = "Returns full merchant profile. " +
                    "MERCHANT role can only retrieve their own record.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Merchant found"),
                    @ApiResponse(responseCode = "404", description = "Merchant not found"),
                    @ApiResponse(responseCode = "403", description = "Insufficient role or not your merchant")
            }
    )
    public MerchantResponse getById(
            @Parameter(description = "Merchant UUID") @PathVariable UUID merchantId) {
        return merchantService.getById(merchantId);
    }

    // ── READ (paginated list) ─────────────────────────────────────────────────

    @GetMapping
    @PreAuthorize("hasAnyRole('SALES_REP', 'ADMIN', 'SUPPORT', 'FINANCE', 'DOCTOR')")
    @Operation(
            summary     = "List merchants with optional filters",
            description = "Returns a paginated list of merchant summaries. " +
                    "Supports filtering by KYC status, installment type, and governorate. " +
                    "Pagination: ?page=0&size=20&sort=createdAt,desc",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Page of merchant summaries"),
                    @ApiResponse(responseCode = "403", description = "Insufficient role")
            }
    )
    public Page<MerchantResponse> getAll(
            @RequestParam(required = false) KycStatus kycStatus,

            @RequestParam(required = false) String governorate,

            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable
    ) {
        return merchantService.getAll(kycStatus, governorate, pageable);
    }

    // ── UPDATE ────────────────────────────────────────────────────────────────

    @PutMapping("/{merchantId}")
    @PreAuthorize("hasAnyRole('SALES_REP', 'ADMIN') " +
            "or (hasRole('MERCHANT') and @merchantSecurity.isOwner(authentication, #merchantId))")
    @Operation(
            summary     = "Update merchant details",
            description = "Partial update — only provided fields are changed. " +
                    "installmentType and idmsAccountRef are intentionally excluded; " +
                    "changes to those require an approved AdjustmentRequest. " +
                    "ADMIN/SALES_REP changes apply immediately. A MERCHANT updating their own " +
                    "record instead stages the diff as a pending edit request (see the response's " +
                    "pendingEditRequest field) — nothing changes on the live record, and nothing " +
                    "doctors see, until an admin approves it via the review endpoint below.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Merchant updated, or edit staged for review"),
                    @ApiResponse(responseCode = "404", description = "Merchant not found"),
                    @ApiResponse(responseCode = "409", description = "Email or phone already taken"),
                    @ApiResponse(responseCode = "403", description = "Insufficient role or not your merchant")
            }
    )
    public MerchantResponse update(
            @Parameter(description = "Merchant UUID") @PathVariable UUID merchantId,
            @Valid @RequestBody UpdateMerchantRequest request,
            @AuthenticationPrincipal DocStorePrincipal principal
    ) {
        if (principal.role() == UserRole.MERCHANT) {
            return merchantService.submitEditForReview(merchantId, request, principal.userId());
        }
        return merchantService.update(merchantId, request);
    }

    @PatchMapping("/{merchantId}/edit-requests/{requestId}/review")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary     = "Approve or reject a merchant's pending self-service edit",
            description = "Admin-only. Approving applies the staged changes to the live merchant " +
                    "record exactly like the immediate ADMIN update above; rejecting discards them " +
                    "— the merchant keeps their old, live values. Re-reviewing an already-decided " +
                    "request is rejected.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Edit request reviewed"),
                    @ApiResponse(responseCode = "404", description = "Merchant or edit request not found"),
                    @ApiResponse(responseCode = "409", description = "Edit request was already reviewed")
            }
    )
    public MerchantResponse reviewEditRequest(
            @Parameter(description = "Merchant UUID") @PathVariable UUID merchantId,
            @Parameter(description = "Edit request UUID") @PathVariable UUID requestId,
            @Valid @RequestBody ReviewMerchantEditRequestRequest request,
            @AuthenticationPrincipal DocStorePrincipal principal
    ) {
        return merchantService.reviewEditRequest(merchantId, requestId, request, principal.userId());
    }

    // ── DELETE ────────────────────────────────────────────────────────────────

    @DeleteMapping("/{merchantId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary     = "Soft-delete a merchant",
            description = "Sets deletedAt on both the Merchant and its linked User record. " +
                    "The merchant disappears from all queries due to @SQLRestriction. " +
                    "Only ADMIN can delete a merchant.",
            responses   = {
                    @ApiResponse(responseCode = "204", description = "Merchant deleted"),
                    @ApiResponse(responseCode = "404", description = "Merchant not found"),
                    @ApiResponse(responseCode = "403", description = "Only ADMIN can delete")
            }
    )
    public void delete(
            @Parameter(description = "Merchant UUID") @PathVariable UUID merchantId) {
        merchantService.delete(merchantId);
    }
}
