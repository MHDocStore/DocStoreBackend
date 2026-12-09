// LogoutRequest.java
package com.qicard.docstore.modules.auth.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "Revoke the current session's refresh token")
public class LogoutRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "The refresh token for the session to be revoked")
    private String refreshToken;
}