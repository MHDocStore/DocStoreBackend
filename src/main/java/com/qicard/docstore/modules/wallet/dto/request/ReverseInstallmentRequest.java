package com.qicard.docstore.modules.wallet.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReverseInstallmentRequest {
    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String reason;
}
