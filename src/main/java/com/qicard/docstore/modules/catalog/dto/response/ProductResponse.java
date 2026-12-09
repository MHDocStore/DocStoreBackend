package com.qicard.docstore.modules.catalog.dto.response;

import com.qicard.docstore.modules.catalog.dto.BrandDTO;
import com.qicard.docstore.modules.catalog.dto.request.InstallmentConfigDTO;
import com.qicard.docstore.modules.catalog.dto.request.ProductUnitDTO;
import com.qicard.docstore.modules.catalog.enums.ProductStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@Schema(description = "Full product details")
public class ProductResponse {

    private UUID          productId;
    private UUID          merchantId;
    private String        nameEn;
    private String        nameAr;
    private String        descriptionEn;
    private String        descriptionAr;
    private String        category;
    private BrandDTO brand;
    private ProductStatus status;
    private UUID reviewedById;
    private String reviewNote;
    private OffsetDateTime reviewedAt;
    private String countryOfOrigin;
    private Integer productLowStockThreshold;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private boolean hasDiscount;
    private List<ProductUnitDTO>       units;
    private List<String>      imagesUrls;
    private InstallmentConfigDTO installmentConfig;

}