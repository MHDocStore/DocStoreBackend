// DoctorRegisterInitiateRequest.java
package com.qicard.docstore.modules.auth.dto.request;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Doctor self-registration — Step 1: send WhatsApp OTP to phone")
public class DoctorRegisterInitiateRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Pattern(
            regexp = "^\\+(9647\\d{9}|20(10|11|12|15)\\d{8})$",
            message = ApiErrorCodes.INVALID_PHONE_FORMAT
    )
    @Schema(example = "+9647801234567", description = "Doctor's Iraqi mobile number in E.164 format")
    private String phone;
}