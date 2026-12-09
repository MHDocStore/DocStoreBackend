package com.qicard.docstore.modules.catalog.mapper;

import com.qicard.docstore.modules.catalog.dto.BrandDTO;
import com.qicard.docstore.modules.catalog.dto.request.DiscountTierDTO;
import com.qicard.docstore.modules.catalog.dto.request.InstallmentConfigDTO;
import com.qicard.docstore.modules.catalog.dto.request.ProductUnitDTO;
import com.qicard.docstore.modules.catalog.dto.response.ProductResponse;
import com.qicard.docstore.modules.catalog.entity.*;
import com.qicard.docstore.modules.catalog.enums.UnitType;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.math.BigDecimal;
import java.util.List;

@Mapper(componentModel = "spring")
public interface ProductMapper {

    // ── Full response ─────────────────────────────────────────

    @Mapping(target = "productId",  source = "id")
    @Mapping(target = "merchantId", source = "merchant.id")
    @Mapping(target = "category", source = "category.code")
    @Mapping(target = "imagesUrls", source = "product.imagesUrls")
    @Mapping(target = "countryOfOrigin", source = "countryOfOrigin")
    @Mapping(target = "productLowStockThreshold", source = "productLowStockThreshold")
    @Mapping(target = "reviewedById", source = "reviewedBy.id")
    ProductResponse toResponse(Product product);

    @Mapping(target = "unitId", source = "id")
    ProductUnitDTO toUnitResponse(ProductUnit unit);

    @Mapping(target = "tierId", source = "id")
    DiscountTierDTO toTierResponse(DiscountTier tier);

    @Mapping(target = "available", source = "available")
    InstallmentConfigDTO toInstallmentConfigResponse(
            ProductInstallmentConfig config);

    @Mapping(target = "id", source = "id")
    @Mapping(target = "name", source = "name")
    @Mapping(target = "logoUrl", source = "logoUrl")
    BrandDTO toBrandResponse(Brand brand);

    // ── Custom implementation for hasDiscount ─────────────────

    @AfterMapping
    default void setHasDiscount(Product product, @MappingTarget ProductResponse response) {
        boolean hasDiscount = product.getUnits() != null && product.getUnits().stream()
                .anyMatch(unit -> (unit.getDiscountPrice() != null
                        && unit.getDiscountPrice().compareTo(BigDecimal.ZERO) > 0)
                            ||(unit.getDiscountTiers()!=null && !unit.getDiscountTiers().isEmpty()));
        response.setHasDiscount(hasDiscount);
    }

}