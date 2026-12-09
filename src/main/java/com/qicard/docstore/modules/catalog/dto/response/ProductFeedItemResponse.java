package com.qicard.docstore.modules.catalog.dto.response;

import com.qicard.docstore.modules.catalog.dto.request.ProductUnitDTO;
import com.qicard.docstore.modules.catalog.enums.FeedSection;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.UUID;

/**
 * Compact product card shown in each home-feed section.
 * The Flutter app renders one of these per card in the horizontal carousel.
 */
@Data
@Builder
@Schema(description = "Product card for the catalog home feed")
public class ProductFeedItemResponse {

    @Schema(description = "Product UUID")
    private UUID productId;

    private String nameEn;

    private String nameAr;

    private String descriptionEn;

    private String descriptionAr;

    @Schema(description = "Manufacturer company nameEn")
    private String brandName;

    @Schema(description = "Medical speciality tag")
    private String category;

    private String countryOfOrigin;

    @Schema(description = "URL of the first confirmed product image used as thumbnail")
    private String thumbnailUrl;

    @Valid
    @Schema(description = "Product images — upload to Firebase first, then pass the URLs here")
    private List<String> imagesUrls;

    @Schema(description = "Merchant UUID")
    private UUID merchantId;

    @Schema(description = "Merchant store nameEn shown on the card")
    private String merchantStoreName;

    // ── Pricing ───────────────────────────────────────────────────────────────

    @Schema(description = "Price options per unit type (PIECE / BOX)")
    private List<ProductUnitDTO> units;

    @Schema(description = "True when at least one unit has an active discount_price")
    private boolean hasDiscount;

    // ── Installment preview ───────────────────────────────────────────────────

    @Schema(description = "True when this product supports installment payment")
    private boolean installmentAvailable;


    private InstallmentType installmentType;

    // ── Feed metadata ─────────────────────────────────────────────────────────

    @Schema(description = "Which feed section this item belongs to (null for search results)")
    private FeedSection section;

    @Schema(description = "Total confirmed order count — drives best-sellers ranking")
    private Long orderCount;

    // ─────────────────────────────────────────────────────────────────────────
}
