package com.qicard.docstore.modules.orders.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import jakarta.validation.constraints.NotBlank;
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
public class AssignCaptainRequest {

    @NotNull(message = ValidationMessageKeys.REQUIRED)
    private UUID merchantId;

    @NotNull(message = ValidationMessageKeys.REQUIRED)
    private UUID orderId;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String captainPhone;
}
