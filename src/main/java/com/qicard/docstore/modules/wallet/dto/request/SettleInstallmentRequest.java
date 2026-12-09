package com.qicard.docstore.modules.wallet.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SettleInstallmentRequest {
    /** External bank/transfer reference — shown on the printed receipt. */
    private String externalRef;
    private String note;
}
