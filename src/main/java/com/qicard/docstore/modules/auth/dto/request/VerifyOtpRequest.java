// StaffVerifyOtpRequest.java
package com.qicard.docstore.modules.auth.dto.request;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
@Schema(description = "Staff login — Factor 2: WhatsApp OTP verification")
public class VerifyOtpRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Pattern(
            regexp = "^\\+(9647\\d{9}|20(10|11|12|15)\\d{8})$",
            message = ApiErrorCodes.INVALID_PHONE_FORMAT
    )    @Schema(example = "+9647801234567")
    private String phone;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "sessionToken returned from POST /auth/login")
    private String sessionToken;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Pattern(regexp = "^[0-9]{6}$", message = ApiErrorCodes.OTP_REQUIRED)
    @Schema(example = "192847")
    private String otp;

    @Schema(description = "Current FCM push token for this device — stored on the user so " +
            "order notifications can be delivered. Optional; omit if the app doesn't have one yet.")
    private String fcmToken;
}