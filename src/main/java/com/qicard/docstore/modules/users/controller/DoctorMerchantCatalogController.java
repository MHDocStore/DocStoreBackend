package com.qicard.docstore.modules.users.controller;

import com.qicard.docstore.common.enums.KycStatus;
import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.users.dto.response.DoctorMerchantCatalogResponse;
import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.users.repository.MerchantRepository;
import com.qicard.docstore.modules.users.enums.UserStatus;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/catalog/merchants")
@RequiredArgsConstructor
@Slf4j
public class DoctorMerchantCatalogController {

    private final MerchantRepository merchantRepository;

    @GetMapping
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "List active, approved merchant storefronts for doctors")
    public Page<DoctorMerchantCatalogResponse> getDoctorCatalog(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PageableDefault(size = 100, sort = "createdAt") Pageable pageable
    ) {
        log.info("Doctor merchant catalog requested: userId={} page={} size={} sort={}",
                principal.userId(), pageable.getPageNumber(), pageable.getPageSize(), pageable.getSort());

        Page<DoctorMerchantCatalogResponse> result = merchantRepository
                .findDoctorCatalog(KycStatus.APPROVED, UserStatus.ACTIVE, pageable)
                .map(DoctorMerchantCatalogController::toResponse);

        log.info("Doctor merchant catalog returned: userId={} page={} returned={} total={} totalPages={} filters=kyc:{},userStatus:{}",
                principal.userId(), pageable.getPageNumber(), result.getNumberOfElements(),
                result.getTotalElements(), result.getTotalPages(), KycStatus.APPROVED, UserStatus.ACTIVE);
        return result;
    }

    private static DoctorMerchantCatalogResponse toResponse(Merchant merchant) {
        String ownerName = merchant.getUser().getProfile() == null
                ? null
                : merchant.getUser().getProfile().getFullName();
        return new DoctorMerchantCatalogResponse(
                merchant.getId(),
                ownerName,
                merchant.getStoreName(),
                merchant.getStoreDescription(),
                merchant.getLogoUrl(),
                merchant.getGovernorate()
        );
    }
}
