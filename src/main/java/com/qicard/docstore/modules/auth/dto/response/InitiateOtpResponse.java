// InitiateOtpResponse.java
package com.qicard.docstore.modules.auth.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@Schema(description = "Returned after any OTP initiate call — contains the sessionToken needed for the confirm step")
public class InitiateOtpResponse {

    @Schema(
            description = "Short-lived token that binds the OTP submission to this exact initiate call. " +
                    "Pass this back in the confirm request. Expires when the OTP expires (5 minutes).",
            example = "a3f8c2d1e4b7..."
    )
    private String sessionToken;

    @Schema(
            description = "Masked phone number shown in the UI so the user knows where the OTP was sent. " +
                    "Only returned for staff login — null for doctor flows.",
            example = "+964 *** *** 4567",
            nullable = true
    )
    private String maskedPhone;

    @Schema(
            description = "OTP expiry duration in seconds — always 300 (5 minutes).",
            example = "300"
    )
    private int expiresInSeconds;
}