package com.qicard.docstore.modules.catalog.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Top-level response for GET /api/v1/catalog/feed.
 * Three sections — each rendered as a horizontal scroll carousel in Flutter.
 */
@Data
@Builder
@Schema(description = "Home feed: three catalog sections personalised to the doctor's speciality")
public class FeedResponse {

    @Schema(description = "Top 10 products by confirmed order count")
    private List<ProductFeedItemResponse> bestSellers;

    @Schema(description = "10 most recently added products")
    private List<ProductFeedItemResponse> newArrivals;

    @Schema(description = "Up to 10 products with an active discount price on at least one unit")
    private List<ProductFeedItemResponse> flashSales;
}
