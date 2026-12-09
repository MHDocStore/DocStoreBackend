package com.qicard.docstore.modules.wallet.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BulkSettleRequest {
    @NotEmpty(message = ValidationMessageKeys.REQUIRED)
    private List<UUID> installmentIds;
    private String externalRef;
}
