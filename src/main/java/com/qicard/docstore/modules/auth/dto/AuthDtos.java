package com.qicard.docstore.modules.auth.dto;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.constants.ValidationMessageKeys;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.enums.UserStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class AuthDtos {

    // -------------------------------------------------------------------------
    // Requests
    // -------------------------------------------------------------------------


//    public record CredentialsDto(
//            @NotBlank String phone,
//            @NotBlank
//    )
    public record OtpRequestDto(
            @NotBlank(message = ValidationMessageKeys.REQUIRED)
            @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = ApiErrorCodes.INVALID_PHONE_FORMAT)
            String phone
    ) {}

    public record OtpVeriyDto(
            @NotBlank(message = ValidationMessageKeys.REQUIRED)
            @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = ApiErrorCodes.INVALID_PHONE_FORMAT)
            String phone,

            @NotBlank(message = ValidationMessageKeys.REQUIRED)
            String firebaseIdToken,   // Firebase ID token from the client SDK

            @NotBlank(message = ValidationMessageKeys.REQUIRED)
            String deviceId,

            UserRole role                 // UserRole the user is registering as (first-time only)
    ) {}

    public record RefreshDto(
            @NotBlank(message = ValidationMessageKeys.REQUIRED) String refreshToken,
            @NotBlank(message = ValidationMessageKeys.REQUIRED) String deviceId
    ) {}

    public record LogoutDto(@NotBlank(message = ValidationMessageKeys.REQUIRED) String refreshToken) {}

    // -------------------------------------------------------------------------
    // Responses
    // -------------------------------------------------------------------------

    public record OtpRequestResponseDto(String message) {}  // Same message regardless of phone existence

    public record TokenResponseDto(
            String  accessToken,
            String  refreshToken,
            long    expiresIn,      // seconds (900)
            UserStatus userStatus
            // true = client must POST /auth/2fa/verify before proceeding
    ) {}

    public record RefreshResponseDto(
            String accessToken,
            String refreshToken,
            long   expiresIn,
            UserStatus userStatus
    ) {}
}
