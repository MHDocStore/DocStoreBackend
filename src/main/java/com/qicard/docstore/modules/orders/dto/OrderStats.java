package com.qicard.docstore.modules.orders.dto;

import com.qicard.docstore.modules.orders.enums.OrderStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderStats {
    private UUID merchantId;
    private String merchantName;
    private long totalOrders;
    private Map<OrderStatus, Long> statusCounts;
    private BigDecimal revenueLast30Days;
}