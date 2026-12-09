// StaffPasswordChangeRequest.java
package com.qicard.docstore.modules.auth.dto.request;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "first-login password change — requires PASSWORD_CHANGE_ONLY scoped JWT")
public class PasswordChangeRequest {
    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Pattern(
            regexp = "^\\+(9647\\d{9}|20(10|11|12|15)\\d{8})$",
            message = ApiErrorCodes.INVALID_PHONE_FORMAT
    )    @Schema(example = "+9647901234567")
    private String phone;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Size(min = 8, max = 128, message = ApiErrorCodes.WEAK_PASSWORD)
    @Schema(example = "MyNewP@ssword99", description = "New permanent password")
    private String newPassword;
}