package com.qicard.docstore.modules.orders.dto.request;

import com.qicard.docstore.modules.orders.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Order filter criteria for merchants and admins")
public class OrderFilterRequest {

    @Schema(description = "Filter by order statuses")
    private List<OrderStatus> statuses;

    @Schema(description = "Filter by date range - start")
    private OffsetDateTime startDate;

    @Schema(description = "Filter by date range - end")
    private OffsetDateTime endDate;

    @Schema(description = "Filter by customer ID (for admin)")
    private UUID customerId;

    @Schema(description = "Filter by order ID")
    private UUID orderId;

    @Schema(description = "Filter by merchant ID — matches orders that include at least one item " +
            "from this merchant (admin/global order list only)")
    private UUID merchantId;

    @Schema(description = "Free-text search (admin order list only): matches orders whose id " +
            "contains this text, or whose customer's full name contains it (case-insensitive)")
    private String searchTerm;

    @Schema(description = "Sort field", example = "createdAt")
    private String sortBy;

    @Schema(description = "Sort direction", example = "DESC")
    private String sortDirection;
}