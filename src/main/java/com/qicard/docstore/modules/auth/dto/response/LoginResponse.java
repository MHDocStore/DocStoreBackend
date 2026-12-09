// StaffLoginResponse.java
package com.qicard.docstore.modules.auth.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@Schema(description = "Returned after successful staff Factor 1 (email + password). Factor 2 OTP is now required.")
public class LoginResponse {

    @Schema(description = "Binds the OTP submission to this login attempt. Pass to POST /auth/verify-otp.")
    private String sessionToken;

    @Schema(description = "Masked version of the staff member's registered phone number.", example = "+964 *** *** 7890")
    private String maskedPhone;

    @Schema(description = "OTP expiry in seconds — always 300.", example = "300")
    private int expiresInSeconds;
}