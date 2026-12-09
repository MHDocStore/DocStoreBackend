package com.qicard.docstore.modules.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Powers the admin dashboard's 3 tiles across a chosen dimension (sales / commission / payouts),
 * for all merchants or one merchant (?merchantId=). Invariants:
 *   sales.total == commission.total + payouts.total   (and same split for settled/unsettled)
 *   each block: total == settled + unsettled
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Admin settlement summary with sales (GMV), commission (company earnings) " +
        "and payouts (owed to merchants) dimensions")
public class AdminSettlementSummaryResponse {
    /** GMV — merchant gross price, before commission. */
    private SettlementAmountBlock sales;
    /** Company's commission earnings. */
    private SettlementAmountBlock commission;
    /** What the company owes merchants (net). */
    private SettlementAmountBlock payouts;
    @Builder.Default
    private String currency = "IQD";
}
