package com.qicard.docstore.modules.users.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

/** Public storefront fields exposed to authenticated doctors. */
@Schema(description = "A merchant storefront entry visible to doctors")
public record DoctorMerchantCatalogResponse(
        UUID merchantId,
        String ownerFullName,
        String storeName,
        String storeDescription,
        String logoUrl,
        String governorate
) {}
