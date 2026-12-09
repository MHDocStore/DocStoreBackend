// DTOs/UserRequestDTO.java
package com.qicard.docstore.modules.users.dto.request;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.constants.ValidationMessageKeys;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.enums.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserRequestDTO {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Pattern(regexp = "^\\+(9647\\d{9}|20(10|11|12|15)\\d{8})$",
             message = ApiErrorCodes.INVALID_PHONE_FORMAT)
    private String phone;

    @Email(message = ApiErrorCodes.INVALID_EMAIL_FORMAT)
    private String email;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Size(min = 8, max = 128, message = ApiErrorCodes.WEAK_PASSWORD)
    @Schema(example = "SecureP@ss123")
    private String password;

    @NotNull(message = ValidationMessageKeys.REQUIRED)
    private UserRole role;

    private UserStatus status;

    private Boolean passwordChangeRequired;

    // Profile fields
    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String fullName;

    private String specialityCode;
    private String clinicName;
    private String governorate;
    private String licenseNumber;
    private String avatarUrl;
}