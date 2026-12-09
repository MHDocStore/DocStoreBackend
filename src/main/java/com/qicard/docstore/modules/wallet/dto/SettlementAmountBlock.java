package com.qicard.docstore.modules.wallet.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * total / settled / unsettled triple for one financial dimension (sales, commission, or payouts).
 * Invariant: total == settled + unsettled, always — computed from the same aggregate query so
 * there is no reconciliation step and no drift.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SettlementAmountBlock {
    private BigDecimal total;
    private BigDecimal settled;
    private BigDecimal unsettled;

    public static SettlementAmountBlock of(BigDecimal total, BigDecimal settled) {
        BigDecimal t = total == null ? BigDecimal.ZERO : total;
        BigDecimal s = settled == null ? BigDecimal.ZERO : settled;
        return SettlementAmountBlock.builder()
                .total(t)
                .settled(s)
                .unsettled(t.subtract(s))
                .build();
    }
}
