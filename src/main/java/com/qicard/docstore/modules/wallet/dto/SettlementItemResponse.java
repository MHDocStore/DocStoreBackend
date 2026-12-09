package com.qicard.docstore.modules.wallet.dto;

import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.orders.enums.ItemSettlementStatus;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** One order item row in the merchant/admin settlement list — shared shape for both screens. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SettlementItemResponse {
    private UUID orderItemId;
    private String orderIdempoKey;
    private UUID merchantId;
    private String merchantName;
    private String merchantIdmsAccountRef;
    private String productNameAr;
    private String productNameEn;
    private int qty;
    private BigDecimal grossAmount;
    private BigDecimal commissionAmount;
    private BigDecimal netAmount;
    private PaymentType paymentType;
    private InstallmentType installmentType;
    private Integer installmentMonths;
    private ItemSettlementStatus settlementStatus;
    private OffsetDateTime deliveredAt;
}
