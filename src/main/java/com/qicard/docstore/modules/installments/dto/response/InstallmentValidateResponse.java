package com.qicard.docstore.modules.installments.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InstallmentValidateResponse {

    /** Always true when this DTO is returned — a rejection is thrown as an error instead. */
    @Builder.Default
    private boolean otpSent = true;

    /** AQSATI's own confirmation message (Arabic), safe to show to the user as-is. */
    private String message;
}
