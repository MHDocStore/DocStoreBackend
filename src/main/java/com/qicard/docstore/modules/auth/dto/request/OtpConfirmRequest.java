// OtpConfirmRequest.java  — shared by doctor login confirm
package com.qicard.docstore.modules.auth.dto.request;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
@Schema(description = "OTP confirmation — shared shape for doctor login confirm")
public class OtpConfirmRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "sessionToken returned from the initiate step")
    private String sessionToken;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Pattern(regexp = "^[0-9]{6}$", message = ApiErrorCodes.OTP_REQUIRED)
    @Schema(example = "371829")
    private String otp;
}