package com.qicard.docstore.modules.catalog.mapper;

import com.qicard.docstore.modules.catalog.dto.request.ProductUnitDTO;
import com.qicard.docstore.modules.catalog.dto.response.ProductFeedItemResponse;
import com.qicard.docstore.modules.catalog.entity.Product;
import com.qicard.docstore.modules.catalog.entity.ProductInstallmentConfig;
import com.qicard.docstore.modules.catalog.enums.FeedSection;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Maps a Product entity to a ProductFeedItemResponse DTO.
 *
 * Kept as a manual mapper (not MapStruct) because the installment math and
 * thumbnail resolution are logic-heavy and easier to unit-test as plain Java.
 *
 * Requires the product to be loaded with:
 *   - product.getUnits()             (LAZY — must be inside @Transactional)
 *   - product.getImages()            (LAZY — must be inside @Transactional)
 *   - product.getInstallmentConfig() (LAZY — must be inside @Transactional)
 *   - product.getMerchant()          (LAZY — must be inside @Transactional)
 */
@Component
public class FeedMapper {

    @Autowired
    protected ProductMapper productMapper;

    /**
     * @param product    fully loaded Product entity
     * @param section    which feed section this card belongs to (null for search results)
     * @param orderCount pre-fetched confirmed order count
     */
    public ProductFeedItemResponse toFeedItem(
            Product product,
            FeedSection section,
            Long orderCount
    ) {
        List<ProductUnitDTO> units = product.getUnits()
                .stream()
                .map(productMapper::toUnitResponse)
                .toList();

        boolean hasDiscount = product.getUnits().stream()
                .anyMatch(u -> u.getDiscountPrice() != null);

        // First confirmed image by sort_order is the thumbnail
        String thumbnailUrl = null;
        if(product.getImagesUrls() != null && !product.getImagesUrls().isEmpty()){
            thumbnailUrl = product.getImagesUrls().get(0);
        }

        // ── Installment preview ───────────────────────────────────────────────
        ProductInstallmentConfig config = product.getInstallmentConfig();
        boolean installmentAvailable = config != null
                && Boolean.TRUE.equals(config.isAvailable());

        return ProductFeedItemResponse.builder()
                .productId(product.getId())
                .nameEn(product.getNameEn())
                .nameAr(product.getNameAr())
                .descriptionEn(product.getDescriptionEn())
                .descriptionAr(product.getDescriptionAr())
                .brandName(product.getBrand().getName())
                .category(product.getCategory().getCode())
                .countryOfOrigin(product.getCountryOfOrigin())
                .thumbnailUrl(thumbnailUrl)
                .imagesUrls(product.getImagesUrls())
                .merchantId(product.getMerchant().getId())
                .merchantStoreName(product.getMerchant().getStoreName())
                .units(units)
                .hasDiscount(hasDiscount)
                .installmentAvailable(installmentAvailable)
                .installmentType(installmentAvailable?config.getType():null)
                .section(section)
                .orderCount(orderCount)
                .build();
    }

    // ── Private helpers ───────────────────────────────────────────────────────

//    /**
//     * Reads the commission rate from the merchant's InstallmentType.
//     * InstallmentType lives in com.qicard.docstore.modules.installments.enums
//     * — already imported in Merchant.java.
//     * Falls back to 8% if the merchant has no installment type set.
//     */
//    private BigDecimal commissionRate(Product product) {
//        InstallmentType type = product.getMerchant() != null
//                ? product.getMerchant().getInstallmentType()
//                : null;
//
//        if (type == null) return EIGHT_PCT_RATE;
//
//        return switch (type) {
//            case MONTHES_36 -> TWENTY_PCT_RATE;
//            default         -> EIGHT_PCT_RATE;
//        };
//    }
}
