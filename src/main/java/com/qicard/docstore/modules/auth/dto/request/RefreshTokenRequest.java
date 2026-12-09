// RefreshTokenRequest.java
package com.qicard.docstore.modules.auth.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "Rotate refresh token and issue a new JWT")
public class RefreshTokenRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "The raw refresh token returned from a previous login or refresh call")
    private String refreshToken;

    @Schema(description = "Current FCM push token for this device — re-sent on every refresh " +
            "(including a biometric-unlock re-auth) so it never goes stale. Optional.")
    private String fcmToken;
}