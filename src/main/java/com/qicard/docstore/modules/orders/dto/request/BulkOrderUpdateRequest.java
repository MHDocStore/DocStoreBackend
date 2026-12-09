package com.qicard.docstore.modules.orders.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import com.qicard.docstore.modules.orders.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request for bulk order operations")
public class BulkOrderUpdateRequest {

    @NotEmpty(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "List of order IDs to update", required = true)
    private List<UUID> orderIds;

    @NotNull(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "New status for all selected orders", required = true)
    private OrderStatus status;

    @Schema(description = "Note for the bulk update")
    private String note;

    @Schema(description = "Reason for the bulk update")
    private String reason;
}