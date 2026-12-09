package com.qicard.docstore.modules.users.controller;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.users.dto.request.CreateMerchantDocumentRequest;
import com.qicard.docstore.modules.users.dto.request.ReviewMerchantDocumentRequest;
import com.qicard.docstore.modules.users.dto.response.MerchantDocumentResponse;
import com.qicard.docstore.modules.users.enums.MerchantDocumentStatus;
import com.qicard.docstore.modules.users.service.MerchantDocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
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

import java.util.List;
import java.util.UUID;

// Rooted at /api/v1/documents (not /api/v1/merchants/{merchantId}/documents)
// so merchantId is never the first path segment. Every sub-path below is
// relative to this class-level @RequestMapping.
//
// Note: @RestController's value() sets the Spring bean name, NOT a URL
// prefix — that's @Controller's `value` being aliased, a common trap. The
// actual route prefix has to come from @RequestMapping on the class.
@RestController
@RequestMapping("/api/v1/documents")
@RequiredArgsConstructor
@Tag(
        name        = "Merchant Documents",
        description = "Document links (e.g. KYC documents) attached to a merchant."
)
public class MerchantDocumentController {

    private final MerchantDocumentService merchantDocumentService;

    // Read is open to any authenticated DOCTOR too — shown on the product detail
    // page as the merchant's verification/KYC documents. DOCTOR only ever sees
    // APPROVED documents (see MerchantDocumentService#getByMerchantId); admin
    // back office and the owning merchant see every status, PENDING included.
    @GetMapping("/merchant/{merchantId}")
    @PreAuthorize("hasRole('DOCTOR') or hasAnyRole('ADMIN', 'SUPPORT', 'SALES_REP') " +
            "or (hasRole('MERCHANT') and @merchantSecurity.isOwner(authentication, #merchantId))")
    @Operation(
            summary     = "Get document links for a merchant",
            description = "Returns all document links attached to the given merchant. DOCTOR callers " +
                    "only see APPROVED documents; other roles see every review status.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "List of merchant documents"),
                    @ApiResponse(responseCode = "404", description = "Merchant not found")
            }
    )
    public List<MerchantDocumentResponse> getByMerchantId(
            @Parameter(description = "Merchant UUID") @PathVariable UUID merchantId,
            @AuthenticationPrincipal DocStorePrincipal principal) {
        return merchantDocumentService.getByMerchantId(merchantId, principal.role());
    }

    @PostMapping("/merchant/{merchantId}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT', 'SALES_REP') " +
            "or (hasRole('MERCHANT') and @merchantSecurity.isOwner(authentication, #merchantId))")
    @Operation(
            summary     = "Attach a document link to a merchant",
            description = "Saves a document link (docLink, docName) for the given merchant. Always starts " +
                    "out PENDING — it is not visible to DOCTOR users until an admin approves it via the " +
                    "review endpoint below.",
            responses   = {
                    @ApiResponse(responseCode = "201", description = "Document saved"),
                    @ApiResponse(responseCode = "404", description = "Merchant not found")
            }
    )
    public MerchantDocumentResponse create(
            @Parameter(description = "Merchant UUID") @PathVariable UUID merchantId,
            @Valid @RequestBody CreateMerchantDocumentRequest request) {
        return merchantDocumentService.create(merchantId, request);
    }

    @PatchMapping("/{documentId}/merchant/{merchantId}/review")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary     = "Approve or reject a pending merchant document",
            description = "Admin-only. A document a merchant submits starts as PENDING and is invisible " +
                    "to DOCTOR users until an admin reviews it here. Re-reviewing an already-decided " +
                    "document is rejected — reject then re-upload instead.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Document reviewed"),
                    @ApiResponse(responseCode = "404", description = "Merchant or document not found"),
                    @ApiResponse(responseCode = "409", description = "Document was already reviewed")
            }
    )
    public MerchantDocumentResponse review(
            @Parameter(description = "Merchant UUID") @PathVariable UUID merchantId,
            @Parameter(description = "Document UUID") @PathVariable UUID documentId,
            @Valid @RequestBody ReviewMerchantDocumentRequest request,
            @AuthenticationPrincipal DocStorePrincipal principal) {
        return merchantDocumentService.review(merchantId, documentId, request, principal.userId());
    }

    @DeleteMapping("/{documentId}/merchant/{merchantId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT', 'SALES_REP') " +
            "or (hasRole('MERCHANT') and @merchantSecurity.isOwner(authentication, #merchantId))")
    @Operation(
            summary     = "Remove a document link from a merchant",
            description = "Soft-deletes the document link. It no longer appears in GET, " +
                    "but the underlying storage file (e.g. Cloudinary) is left untouched.",
            responses   = {
                    @ApiResponse(responseCode = "204", description = "Document removed"),
                    @ApiResponse(responseCode = "404", description = "Merchant or document not found")
            }
    )
    public void delete(
            @Parameter(description = "Merchant UUID") @PathVariable UUID merchantId,
            @Parameter(description = "Document UUID") @PathVariable UUID documentId) {
        merchantDocumentService.delete(merchantId, documentId);
    }

    // ══════════════════════════════════════════════════════════════════════════
    // ADMIN / SUPPORT — KYC review queue (/api/v1/documents/all)
    // ══════════════════════════════════════════════════════════════════════════

    @GetMapping("/all")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(
            summary     = "List merchant documents across all merchants",
            description = "Admin KYC review queue. Optionally filter by merchantId and/or status; " +
                    "PENDING documents are sorted first.",
            responses   = {
                    @ApiResponse(responseCode = "200", description = "Page of merchant documents")
            }
    )
    public Page<MerchantDocumentResponse> listAll(
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false) MerchantDocumentStatus status,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return merchantDocumentService.getAll(merchantId, status, pageable);
    }
}
