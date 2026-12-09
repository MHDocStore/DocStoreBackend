package com.qicard.docstore.modules.wallet.controller;

import com.qicard.docstore.modules.orders.enums.ItemSettlementStatus;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import com.qicard.docstore.modules.wallet.dto.MerchantSettlementSummaryResponse;
import com.qicard.docstore.modules.wallet.dto.SettlementInstallmentResponse;
import com.qicard.docstore.modules.wallet.dto.SettlementItemResponse;
import com.qicard.docstore.modules.wallet.services.SettlementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/merchant/settlements")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Merchant Settlements", description = "Merchant-facing view of the company↔merchant settlement schedule")
@SecurityRequirement(name = "Bearer Authentication")
public class MerchantSettlementController {

    private final SettlementService settlementService;

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('ADMIN', 'FINANCE') or (hasRole('MERCHANT') and @merchantSecurity.isOwner(authentication, #merchantId))")
    @Operation(summary = "Merchant settlement summary (3 tiles)",
            description = "إجمالي المبيعات / مبيعات تمت تسويتها / مبيعات لم تتم تسويتها — net-of-commission amounts owed to this merchant.")
    public ResponseEntity<MerchantSettlementSummaryResponse> getSummary(@RequestParam UUID merchantId) {
        log.info("Getting settlement summary for merchant: {}", merchantId);
        return ResponseEntity.ok(settlementService.getMerchantSummary(merchantId));
    }

    @GetMapping("/items")
    @PreAuthorize("hasAnyRole('ADMIN', 'FINANCE') or (hasRole('MERCHANT') and @merchantSecurity.isOwner(authentication, #merchantId))")
    @Operation(summary = "List settlement items",
            description = "Paginated, filterable list of this merchant's order items with their settlement status. " +
                    "q searches product name and buyer name.")
    public ResponseEntity<Page<SettlementItemResponse>> getItems(
            @RequestParam UUID merchantId,
            @RequestParam(required = false) ItemSettlementStatus status,
            @RequestParam(required = false) PaymentType paymentType,
            @RequestParam(required = false) com.qicard.docstore.modules.wallet.enums.FinancedType financedType,
            @RequestParam(required = false) OffsetDateTime from,
            @RequestParam(required = false) OffsetDateTime to,
            @RequestParam(required = false) Boolean deliveryDateFilter,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<SettlementItemResponse> result = settlementService.searchItems(
                merchantId, status, paymentType, financedType, null, from, to, deliveryDateFilter, q, PageRequest.of(page, size));
        return ResponseEntity.ok(result);
    }

    @GetMapping("/items/{itemId}/installments")
    @PreAuthorize("hasAnyRole('ADMIN', 'FINANCE', 'MERCHANT')")
    @Operation(summary = "Month-by-month installment schedule for a settlement item")
    public ResponseEntity<List<SettlementInstallmentResponse>> getInstallments(@PathVariable UUID itemId) {
        return ResponseEntity.ok(settlementService.getInstallmentsForItem(itemId));
    }
}
