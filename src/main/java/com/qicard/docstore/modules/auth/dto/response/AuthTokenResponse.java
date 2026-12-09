// AuthTokenResponse.java
package com.qicard.docstore.modules.auth.dto.response;

import com.qicard.docstore.modules.users.enums.UserStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.util.Set;
import java.util.UUID;

@Data
@Builder
@Schema(description = "Issued on successful authentication or token refresh")
public class AuthTokenResponse {

    @Schema(description = "RS256 signed JWT. Expires in 15 minutes.", example = "eyJhbGci...")
    private String accessToken;

    @Schema(description = "JWT expiry in seconds from issuance — always 900 (15 minutes).", example = "900")
    private int expiresIn;

    @Schema(description = "Raw refresh token. 14-day sliding window. Single-use — rotated on each call to /auth/refresh.", example = "dGhpcyBpcyBh...")
    private String refreshToken;

    @Schema(
            description = "JWT scope. NORMAL = full role access. PASSWORD_CHANGE_ONLY = only POST /auth/password/change is permitted.",
            example = "NORMAL",
            allowableValues = {"NORMAL", "PASSWORD_CHANGE_ONLY"}
    )
    private String scope;

    @Schema(description = "The authenticated user's role.", example = "DOCTOR")
    private String role;

    private UserStatus userStatus;

    private UUID userId;

    private UUID merchantId;

    private String merchantName;

    private Set<String> grantedFeatures;
}