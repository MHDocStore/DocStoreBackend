package com.qicard.docstore.modules.installments.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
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
public class InstallmentConfirmRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String sessionId;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String otp;

    @NotNull(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Delivery address ID — same one selected at checkout")
    private UUID addressId;

    @Schema(description = "Idempotency key for exactly-once order creation, same convention as POST /orders")
    private String idempotencyKey;

    @Schema(description = "Optional order note")
    private String note;
}
