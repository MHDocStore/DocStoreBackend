// DTOs/UserUpdateDTO.java
package com.qicard.docstore.modules.users.dto.request;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.enums.UserStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserUpdateDTO {

    @Pattern(
            regexp = "^\\+(9647\\d{9}|20(10|11|12|15)\\d{8})$",
            message = ApiErrorCodes.INVALID_PHONE_FORMAT
    )
    private String phone;

    @Email(message = ApiErrorCodes.INVALID_EMAIL_FORMAT)
    private String email;

    private String password;
    private UserRole role;
    private UserStatus status;
    private Boolean passwordChangeRequired;

    // Profile fields
    private String fullName;
    private String specialityCode;
    private String clinicName;
    private String governorate;
    private String licenseNumber;
    private String avatarUrl;
    private String qiCardId;
}