package com.qicard.docstore.modules.orders.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import com.qicard.docstore.modules.orders.enums.OrderItemStatus;
import com.qicard.docstore.modules.orders.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to update order status")
public class OrderUpdateRequest {

    @NotNull(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "New order status", required = true)
    private OrderStatus status;

    @Schema(description = "Note for status change")
    private String note;

    @Schema(description = "Reason for cancellation/refund")
    private String reason;

    @Schema(description = "Specific item status update (for merchant item-level updates)")
    private ItemStatusUpdate itemUpdate;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Item-level status update")
    public static class ItemStatusUpdate {
        @NotNull(message = ValidationMessageKeys.REQUIRED)
        private UUID orderItemId;

        @NotNull(message = ValidationMessageKeys.REQUIRED)
        private OrderItemStatus status;

        private String note;
    }
}