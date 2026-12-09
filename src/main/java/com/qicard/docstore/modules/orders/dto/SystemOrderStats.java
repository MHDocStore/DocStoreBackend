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
public class SystemOrderStats {
    private long totalOrders;
    private Map<OrderStatus, Long> statusCounts;
    private BigDecimal totalRevenue;
    private BigDecimal revenueLast30Days;
    private long ordersRequiringAttention;
    private Map<UUID, Long> ordersPerMerchant;
    private Map<String, Long> ordersByDate;  // Date string -> count
}