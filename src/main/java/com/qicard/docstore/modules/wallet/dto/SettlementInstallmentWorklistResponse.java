package com.qicard.docstore.modules.wallet.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.qicard.docstore.modules.wallet.enums.InstallmentRowStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * One row of the admin "installments due in a date range" worklist — same shape as
 * {@link SettlementInstallmentResponse} plus the merchant/order/product context needed to
 * display a flat cross-merchant list, and {@code earlierUnsettled}: every still-PENDING row of
 * the same item with a lower seq than this one.
 *
 * <p>Settling is enforced in strict seq order server-side ({@code SettlementService.
 * validateBulkOrdering}) — a row with a non-empty {@code earlierUnsettled} will be rejected by
 * bulk-settle unless those rows are included in the same request. This field lets the admin UI
 * surface that upfront (a warning card listing exactly which earlier months block this one, each
 * individually selectable) instead of the admin discovering it only after a rejected request.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SettlementInstallmentWorklistResponse {
    private UUID id;
    private UUID orderItemId;
    private String orderIdempoKey;
    private UUID merchantId;
    private String merchantName;
    private String productNameAr;
    private String productNameEn;
    private int seq;
    private LocalDate dueDate;
    @JsonProperty("isDateProvisional")
    private boolean isDateProvisional;
    private BigDecimal amount;
    private BigDecimal commissionShare;
    private InstallmentRowStatus status;
    private OffsetDateTime settledAt;
    private List<SettlementInstallmentResponse> earlierUnsettled;

    /** JPQL projection constructor — earlierUnsettled is computed and set afterward in the service. */
    public SettlementInstallmentWorklistResponse(UUID id, UUID orderItemId, String orderIdempoKey,
                                                   UUID merchantId, String merchantName,
                                                   String productNameAr, String productNameEn,
                                                   int seq, LocalDate dueDate, boolean isDateProvisional,
                                                   BigDecimal amount, BigDecimal commissionShare,
                                                   InstallmentRowStatus status, OffsetDateTime settledAt) {
        this.id = id;
        this.orderItemId = orderItemId;
        this.orderIdempoKey = orderIdempoKey;
        this.merchantId = merchantId;
        this.merchantName = merchantName;
        this.productNameAr = productNameAr;
        this.productNameEn = productNameEn;
        this.seq = seq;
        this.dueDate = dueDate;
        this.isDateProvisional = isDateProvisional;
        this.amount = amount;
        this.commissionShare = commissionShare;
        this.status = status;
        this.settledAt = settledAt;
    }
}
