// StaffLoginRequest.java
package com.qicard.docstore.modules.auth.dto.request;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "login — Factor 1: username + password")
public class LoginRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Pattern(
            regexp = "^(\\+(9647\\d{9}|20(10|11|12|15)\\d{8})|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})$",
            message = ValidationMessageKeys.INVALID_FORMAT
    )
    @Schema(example = "+9647801234567")
    private String username;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Size(min = 8, max = 128, message = ApiErrorCodes.WEAK_PASSWORD)
    @Schema(example = "SecureP@ss123")
    private String password;
}