// DoctorLoginInitiateRequest.java
package com.qicard.docstore.modules.auth.dto.request;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
@Schema(description = "Doctor login — Step 1: send WhatsApp OTP to registered phone")
public class DoctorLoginInitiateRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Pattern(
            regexp = "^\\+(9647\\d{9}|20(10|11|12|15)\\d{8})$",
            message = ApiErrorCodes.INVALID_PHONE_FORMAT
    )    @Schema(example = "+9647801234567")
    private String phone;
}