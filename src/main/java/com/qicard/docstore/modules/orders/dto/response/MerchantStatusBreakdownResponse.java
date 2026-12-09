package com.qicard.docstore.modules.orders.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MerchantStatusBreakdownResponse {
    private List<MerchantStatusBreakdownEntry> merchants;
}
