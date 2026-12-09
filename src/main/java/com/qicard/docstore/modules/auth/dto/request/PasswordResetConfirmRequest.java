// StaffPasswordResetConfirmRequest.java
package com.qicard.docstore.modules.auth.dto.request;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Staff password reset — Step 2: verify OTP and set new password")
public class PasswordResetConfirmRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "sessionToken returned from the reset-initiate step")
    private String sessionToken;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Pattern(regexp = "^[0-9]{6}$", message = ApiErrorCodes.OTP_REQUIRED)
    @Schema(example = "847291")
    private String otp;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Size(min = 8, max = 128, message = ApiErrorCodes.WEAK_PASSWORD)
    @Schema(example = "NewSecureP@ss456", description = "New password — minimum 8 characters")
    private String newPassword;
}