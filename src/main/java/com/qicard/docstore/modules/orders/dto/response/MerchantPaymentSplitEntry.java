package com.qicard.docstore.modules.orders.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MerchantPaymentSplitEntry {
    private UUID merchantId;
    private String merchantName;
    private double cardRatio;
    private double installmentRatio;
}
