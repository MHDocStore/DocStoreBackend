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
public class MerchantStatusBreakdownEntry {
    private UUID merchantId;
    private String merchantName;
    private long newCount;
    private long processingCount;
    private long deliveredCount;
    private long cancelledCount;
}
