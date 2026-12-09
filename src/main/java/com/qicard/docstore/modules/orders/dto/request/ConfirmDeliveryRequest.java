package com.qicard.docstore.modules.orders.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to confirm delivery of a merchant's shipped items via QR code scan")
public class ConfirmDeliveryRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String qrPayload;

}