package com.qicard.docstore.modules.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Powers the merchant dashboard's 3 tiles: إجمالي المبيعات / مبيعات تمت تسويتها / مبيعات لم تتم تسويتها.
 * All amounts are net (after the company's commission) — what the merchant is actually owed.
 * Invariant: totalNet == settledAmount + unsettledAmount.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Merchant settlement summary — net-of-commission amounts")
public class MerchantSettlementSummaryResponse {
    private BigDecimal totalGross;
    private BigDecimal totalCommission;
    /** إجمالي المبيعات */
    private BigDecimal totalNet;
    /** مبيعات تمت تسويتها */
    private BigDecimal settledAmount;
    /** مبيعات لم تتم تسويتها */
    private BigDecimal unsettledAmount;
    @Builder.Default
    private String currency = "IQD";
}
