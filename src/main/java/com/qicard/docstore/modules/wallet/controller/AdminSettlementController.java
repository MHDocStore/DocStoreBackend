package com.qicard.docstore.modules.wallet.controller;

import com.qicard.docstore.modules.orders.enums.ItemSettlementStatus;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import com.qicard.docstore.modules.wallet.dto.*;
import com.qicard.docstore.modules.wallet.dto.request.BulkSettleRequest;
import com.qicard.docstore.modules.wallet.dto.request.ReverseInstallmentRequest;
import com.qicard.docstore.modules.wallet.dto.request.SettleInstallmentRequest;
import com.qicard.docstore.modules.wallet.enums.InstallmentRowStatus;
import com.qicard.docstore.modules.wallet.services.SettlementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/settlements")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Admin Settlements", description = "Finance officer view: settle/reverse company↔merchant settlements across all merchants")
@SecurityRequirement(name = "Bearer Authentication")
@PreAuthorize("hasAnyRole('ADMIN', 'FINANCE')")
public class AdminSettlementController {

    private final SettlementService settlementService;

    @GetMapping("/summary")
    @Operation(summary = "Admin settlement summary (3 tiles, sales/commission/payouts)",
            description = "Pass merchantId to scope to one merchant's profile page; omit for the global admin dashboard.")
    public ResponseEntity<AdminSettlementSummaryResponse> getSummary(
            @RequestParam(required = false) UUID merchantId) {
        log.info("Getting admin settlement summary, merchantId: {}", merchantId);
        return ResponseEntity.ok(settlementService.getAdminSummary(merchantId));
    }

    @GetMapping("/items")
    @Operation(summary = "List settlement items across merchants", description = "Every filter is optional.")
    public ResponseEntity<Page<SettlementItemResponse>> getItems(
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false) ItemSettlementStatus settlementStatus,
            @RequestParam(required = false) PaymentType paymentType,
            @RequestParam(required = false) com.qicard.docstore.modules.wallet.enums.FinancedType financedType,
            @RequestParam(required = false) UUID orderId,
            @RequestParam(required = false) OffsetDateTime from,
            @RequestParam(required = false) OffsetDateTime to,
            @RequestParam(required = false) Boolean deliveryDateFilter,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<SettlementItemResponse> result = settlementService.searchItems(
                merchantId, settlementStatus, paymentType, financedType, orderId, from, to, deliveryDateFilter, q, PageRequest.of(page, size));
        return ResponseEntity.ok(result);
    }

    @GetMapping("/items/{itemId}/installments")
    @Operation(summary = "Month-by-month installment schedule for a settlement item")
    public ResponseEntity<List<SettlementInstallmentResponse>> getInstallments(@PathVariable UUID itemId) {
        return ResponseEntity.ok(settlementService.getInstallmentsForItem(itemId));
    }

    @GetMapping("/installments")
    @Operation(summary = "Due/overdue worklist ('المستحقات العاجلة')",
            description = "status defaults to PENDING; dueBefore defaults to today when omitted.")
    public ResponseEntity<Page<SettlementInstallmentResponse>> getWorklist(
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false, defaultValue = "PENDING") InstallmentRowStatus status,
            @RequestParam(required = false) LocalDate dueBefore,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        LocalDate effectiveDueBefore = dueBefore != null ? dueBefore : LocalDate.now();
        Page<SettlementInstallmentResponse> result = settlementService.getDueWorklist(
                merchantId, status, effectiveDueBefore, PageRequest.of(page, size));
        return ResponseEntity.ok(result);
    }

    @GetMapping("/installments/due-range")
    @Operation(summary = "Installments due within a date range, across all merchants",
            description = "Every filter is optional; status defaults to PENDING. Each row carries " +
                    "earlierUnsettled — the same item's still-pending earlier months, if any — so the " +
                    "admin can settle those alongside it in one bulk-settle call instead of hitting " +
                    "SETTLEMENT_OUT_OF_ORDER.")
    public ResponseEntity<Page<SettlementInstallmentWorklistResponse>> getDueRangeInstallments(
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false, defaultValue = "PENDING") InstallmentRowStatus status,
            @RequestParam(required = false) LocalDate dueAfter,
            @RequestParam(required = false) LocalDate dueBefore,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<SettlementInstallmentWorklistResponse> result = settlementService.searchDueInstallments(
                merchantId, status, dueAfter, dueBefore, PageRequest.of(page, size));
        return ResponseEntity.ok(result);
    }

    @PostMapping("/installments/{id}/settle")
    @Operation(summary = "Settle one installment row",
            description = "Only the earliest still-pending row of an item can be settled — settling row #1 of a " +
                    "multi-month schedule anchors every later month's due date to today.")
    public ResponseEntity<SettlementInstallmentResponse> settle(
            @PathVariable UUID id,
            @RequestParam UUID actorUserId,
            @Valid @RequestBody SettleInstallmentRequest request) {
        log.info("Settling installment {} by actor {}", id, actorUserId);
        SettlementInstallmentResponse response = settlementService.settleInstallment(
                id, actorUserId, request.getExternalRef(), request.getNote());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/bulk-settle")
    @Operation(summary = "Settle multiple installment rows in one payout batch",
            description = "Rows are grouped into one Settlement payout batch per merchant. Each item's selected " +
                    "rows must be an in-order prefix of its pending schedule.")
    public ResponseEntity<List<SettlementInstallmentResponse>> bulkSettle(
            @RequestParam UUID actorUserId,
            @Valid @RequestBody BulkSettleRequest request) {
        log.info("Bulk-settling {} installments by actor {}", request.getInstallmentIds().size(), actorUserId);
        return ResponseEntity.ok(settlementService.bulkSettle(
                request.getInstallmentIds(), actorUserId, request.getExternalRef()));
    }

    @PostMapping("/installments/{id}/reverse")
    @Operation(summary = "Reverse a settled installment row",
            description = "Only the most recently settled row of an item can be reversed. Reason is mandatory and audited.")
    public ResponseEntity<SettlementInstallmentResponse> reverse(
            @PathVariable UUID id,
            @RequestParam UUID actorUserId,
            @Valid @RequestBody ReverseInstallmentRequest request) {
        log.info("Reversing installment {} by actor {}", id, actorUserId);
        return ResponseEntity.ok(settlementService.reverseInstallment(id, actorUserId, request.getReason()));
    }
}
