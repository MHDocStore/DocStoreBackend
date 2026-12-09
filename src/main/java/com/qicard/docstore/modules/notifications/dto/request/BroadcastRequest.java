package com.qicard.docstore.modules.notifications.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class BroadcastRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Size(max = 255)
    private String title;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Size(max = 2000)
    private String body;
}
