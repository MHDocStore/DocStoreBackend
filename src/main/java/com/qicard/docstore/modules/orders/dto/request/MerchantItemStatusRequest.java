package com.qicard.docstore.modules.orders.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import com.qicard.docstore.modules.orders.enums.OrderItemStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Merchant request to update his order items status")
public class MerchantItemStatusRequest {

    @NotNull(message = ValidationMessageKeys.REQUIRED)
    @Schema(
        description = "New status for all of this merchant's items in the order",
        allowableValues = {"SHIPPED", "DELIVERED", "CANCELLED"},
        required = true
    )
    private OrderItemStatus status;

    @Schema(description = "Optional note for this status change")
    private String note;
}
