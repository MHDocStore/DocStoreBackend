// DoctorRegisterConfirmRequest.java
package com.qicard.docstore.modules.auth.dto.request;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
@Schema(description = "Doctor self-registration — Step 2: verify OTP and create account")
public class DoctorRegisterConfirmRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "sessionToken returned from the initiate step")
    private String sessionToken;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Pattern(regexp = "^[0-9]{6}$", message = ApiErrorCodes.OTP_REQUIRED)
    @Schema(example = "482910", description = "6-digit WhatsApp OTP")
    private String otp;

    @Schema(description = "Current FCM push token for this device, captured on account creation. Optional.")
    private String fcmToken;
}