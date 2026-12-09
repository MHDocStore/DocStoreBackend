package com.qicard.docstore.modules.orders.controller;

import com.qicard.docstore.modules.orders.dto.response.PaymentSplitResponse;
import com.qicard.docstore.modules.orders.dto.response.SalesChartResponse;
import com.qicard.docstore.modules.orders.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/merchant/dashboard")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Merchant Dashboard", description = "Aggregated stats for the merchant dashboard screen")
@SecurityRequirement(name = "Bearer Authentication")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT') or (hasRole('MERCHANT') and @merchantSecurity.isOwner(authentication, #merchantId))")
public class MerchantDashboardController {

    private final OrderService orderService;

    @GetMapping("/sales-chart")
    @Operation(summary = "Get merchant sales chart",
            description = "Sales totals bucketed by day/week/month for the merchant's non-cancelled " +
                    "order items. period is one of: daily (last 7 days, 7 bars), weekly (last month, " +
                    "~4 weekly bars), monthly (last 3 months, 3 monthly bars), 6months/9months/12months " +
                    "(6/9/12 monthly bars); defaults to daily. If startDate and endDate are both " +
                    "supplied, they override period entirely and the chart is bucketed daily across " +
                    "exactly that custom range (max 10 days).")
    public ResponseEntity<SalesChartResponse> getSalesChart(
            @RequestParam UUID merchantId,
            @RequestParam(defaultValue = "daily") String period,
            @RequestParam(required = false) OffsetDateTime startDate,
            @RequestParam(required = false) OffsetDateTime endDate) {
        log.info("Getting sales chart for merchant: {}, period: {}, startDate: {}, endDate: {}",
                merchantId, period, startDate, endDate);
        return ResponseEntity.ok(orderService.getMerchantSalesChart(merchantId, period, startDate, endDate));
    }

    @GetMapping("/payment-split")
    @Operation(summary = "Get merchant payment split",
            description = "CARD vs INSTALLMENT revenue ratios across the merchant's non-cancelled order items.")
    public ResponseEntity<PaymentSplitResponse> getPaymentSplit(@RequestParam UUID merchantId) {
        log.info("Getting payment split for merchant: {}", merchantId);
        return ResponseEntity.ok(orderService.getMerchantPaymentSplit(merchantId));
    }
}
