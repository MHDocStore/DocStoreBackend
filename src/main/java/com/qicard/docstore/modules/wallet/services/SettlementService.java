package com.qicard.docstore.modules.wallet.services;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.common.service.ConfigsService;
import com.qicard.docstore.common.utils.Util;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.orders.entity.OrderItem;
import com.qicard.docstore.modules.orders.enums.ItemSettlementStatus;
import com.qicard.docstore.modules.orders.repository.OrderItemRepository;
import com.qicard.docstore.modules.payments.enums.PaymentType;
import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.repository.UserRepository;
import com.qicard.docstore.modules.wallet.dto.*;
import com.qicard.docstore.modules.wallet.entity.Settlement;
import com.qicard.docstore.modules.wallet.entity.SettlementEvent;
import com.qicard.docstore.modules.wallet.entity.SettlementInstallment;
import com.qicard.docstore.modules.wallet.enums.InstallmentRowStatus;
import com.qicard.docstore.modules.wallet.enums.SettlementEventAction;
import com.qicard.docstore.modules.wallet.enums.SettlementStatus;
import com.qicard.docstore.modules.wallet.repository.SettlementEventRepository;
import com.qicard.docstore.modules.wallet.repository.SettlementInstallmentRepository;
import com.qicard.docstore.modules.wallet.repository.SettlementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Owns the entire company↔merchant settlement lifecycle:
 *  1. Freezing commission/net amounts on an {@link OrderItem} at order-creation time.
 *  2. Generating the per-item settlement schedule when an item is DELIVERED.
 *  3. Settling / bulk-settling / reversing individual schedule rows.
 *  4. The 3-tile dashboard aggregates for the merchant and admin screens.
 *
 * <p>See the finance logic plan for the full design: the settlement unit is the OrderItem, every
 * delivered item gets 1 row (CARD / FINANCED) or N rows (NON_FINANCED, one per month), and
 * installment due dates are anchored to the real settle date of row #1 once it is paid.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SettlementService {

    // Config keys — see the migration seed script for defaults.
    public static final String KEY_RATE_CASH = "COMMISSION_RATE_CASH";
    public static final String KEY_RATE_INSTALLMENT_10 = "COMMISSION_RATE_INSTALLMENT_10";
    public static final String KEY_RATE_INSTALLMENT_36 = "COMMISSION_RATE_INSTALLMENT_36";
    public static final String KEY_MIN_MONTHS_36 = "INSTALLMENT_36_MIN_MONTHS";
    public static final String KEY_MAX_MONTHS_36 = "INSTALLMENT_36_MAX_MONTHS";
    public static final String KEY_DUE_DAYS_CASH = "SETTLEMENT_DUE_DAYS_CASH";
    public static final String KEY_FIRST_DUE_DAYS_INSTALLMENT = "SETTLEMENT_FIRST_DUE_DAYS_INSTALLMENT";

    private final OrderItemRepository orderItemRepository;
    private final SettlementInstallmentRepository settlementInstallmentRepository;
    private final SettlementEventRepository settlementEventRepository;
    private final SettlementRepository settlementRepository;
    private final UserRepository userRepository;
    private final ConfigsService configsService;
    private final WalletService walletService;

    // ==================== ORDER CREATION: FREEZE COMMISSION ====================

    /**
     * Computes and freezes the commission/net snapshot on a newly-created order item, and
     * validates the installment plan the doctor chose. Must be called before the item is
     * persisted (from {@code OrderService.createOrder}) — changing the config commission rate
     * later must never move a historical item's numbers.
     */
    public void freezeItemFinancials(OrderItem item) {
        PaymentType paymentType = item.getPaymentType() != null ? item.getPaymentType() : PaymentType.CARD;
        InstallmentType installmentType = item.getInstallmentType();

        BigDecimal realGross = grossOf(item);

        BigDecimal gross;
        BigDecimal commission;
        BigDecimal net;
        BigDecimal rate;

        if (paymentType == PaymentType.CARD) {
            // Standard marketplace cut: company takes a rate% commission out of the real sale
            // price, merchant keeps the rest.
            rate = configsService.getBigDecimal(KEY_RATE_CASH, new BigDecimal("1"));
            commission = realGross.multiply(rate)
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            net = realGross.subtract(commission);
            gross = realGross;
        } else {
            if (installmentType == null) {
                throw DocStoreException.badRequest("installmentType is required when paymentType is INSTALLMENT");
            }
            if (installmentType == InstallmentType.FINANCED) {
                item.setInstallmentMonths(10);
            } else {
                int min = configsService.getInt(KEY_MIN_MONTHS_36, 1);
                int max = configsService.getInt(KEY_MAX_MONTHS_36, 18);
                Util.validateInstallment36Months(item.getInstallmentMonths(), min, max);
            }
            if (item.getInstallmentPrice() == null) {
                throw DocStoreException.badRequest("installmentPrice is required when paymentType is INSTALLMENT");
            }
            gross = item.getInstallmentPrice()
                    .multiply(BigDecimal.valueOf(item.getQty()))
                    .multiply(BigDecimal.valueOf(item.getInstallmentMonths()));

            if (installmentType == InstallmentType.NON_FINANCED) {
                // Non-Financed Installment: the merchant-entered installment price is billed to
                // the doctor as-is (no markup). Commission is a % of that INSTALLMENT gross (not the
                // cash price). The figures frozen here are a projection for the item; each monthly
                // row's commission is re-deducted at the then-current global rate when that row is
                // settled (see finalizeInstallmentPayout).
                rate = configsService.getBigDecimal(KEY_RATE_INSTALLMENT_36, new BigDecimal("8"));
                commission = gross.multiply(rate)
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                net = gross.subtract(commission);
            } else {
                // Financed Installment (legacy/unused) — commission is the markup the doctor
                // pays for spreading payment over time, frozen at order-creation as before.
                commission = gross.subtract(realGross);
                if (commission.signum() < 0) {
                    throw new DocStoreException(HttpStatus.BAD_REQUEST, ApiErrorCodes.INVALID_INSTALLMENT_PRICE,
                            "Installment total (installmentPrice x qty x months) must be at least the item's real price");
                }
                net = realGross;
                rate = realGross.signum() == 0
                        ? BigDecimal.ZERO
                        : commission.multiply(BigDecimal.valueOf(100)).divide(realGross, 2, RoundingMode.HALF_UP);
            }
        }

        item.setMerchantGrossAmount(gross);
        item.setCommissionRate(rate);
        item.setCommissionAmount(commission);
        item.setMerchantNetAmount(net);
        item.setSettlementStatus(ItemSettlementStatus.NOT_ELIGIBLE);
        log.info("Item financials frozen: item={} payment={} type={} gross={} commissionRate={}% commission={} net={}",
                item.getId(), paymentType, installmentType, gross, rate, commission, net);
    }

    private BigDecimal grossOf(OrderItem item) {
        BigDecimal discount = item.getDiscountPrice() != null ? item.getDiscountPrice() : BigDecimal.ZERO;
        return item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQty())).subtract(discount);
    }

    // ==================== DELIVERY: GENERATE SCHEDULE ====================

    /**
     * Generates the settlement schedule the moment an item becomes DELIVERED. Idempotent — a
     * second call for the same item is a no-op, so every DELIVERED transition site in
     * OrderService can call this unconditionally.
     */
    @Transactional
    public void onItemDelivered(OrderItem item) {
        if (settlementInstallmentRepository.existsByOrderItemId(item.getId())) {
            return;
        }
        if (item.getDeliveredAt() == null) {
            log.warn("Order item {} delivered without deliveredAt set — skipping schedule generation", item.getId());
            return;
        }
        // Items created before this feature (or before freezeItemFinancials was wired into
        // order creation) never got their commission/net snapshot frozen. Rather than silently
        // skip schedule generation forever for these, freeze it now, lazily, using the item's
        // already-persisted paymentType/installmentType/installmentPrice/unitPrice/qty — the
        // exact same computation freezeItemFinancials does at order-creation time.
        if (item.getMerchantNetAmount() == null) {
            log.info("Order item {} delivered without frozen settlement financials — freezing now", item.getId());
            freezeItemFinancials(item);
            orderItemRepository.save(item);
        }

        boolean multiMonth = item.getPaymentType() == PaymentType.INSTALLMENT
                && item.getInstallmentType() == InstallmentType.NON_FINANCED;
        int n = multiMonth ? Optional.ofNullable(item.getInstallmentMonths()).orElse(1) : 1;
        boolean isCash = item.getPaymentType() != PaymentType.INSTALLMENT;

        List<LocalDate> dueDates = computeProvisionalDueDates(item.getDeliveredAt(), n, isCash);
        // NON_FINANCED rows are built from the installment GROSS (commission is taken off it per
        // row); every other row type is built from the already-net amount, as before.
        List<BigDecimal> grossShares = splitAmount(
                multiMonth ? item.getMerchantGrossAmount() : item.getMerchantNetAmount(), n);
        List<BigDecimal> commissionShares = splitAmount(item.getCommissionAmount(), n);

        List<SettlementInstallment> rows = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            rows.add(SettlementInstallment.builder()
                    .orderItem(item)
                    .merchant(item.getMerchant())
                    .seq(i + 1)
                    .dueDate(dueDates.get(i))
                    .dateProvisional(false)
                    .amount(multiMonth ? grossShares.get(i).subtract(commissionShares.get(i)) : grossShares.get(i))
                    .grossAmount(grossShares.get(i))
                    .commissionShare(commissionShares.get(i))
                    .status(InstallmentRowStatus.PENDING)
                    .build());
        }
        settlementInstallmentRepository.saveAll(rows);

        item.setSettlementStatus(ItemSettlementStatus.PENDING);
        orderItemRepository.save(item);

        // Pending holds what settlement will clear per row: the full gross for NON_FINANCED
        // (commission is only carved out when a row is settled), the net for everything else.
        walletService.creditPendingOnDelivery(item.getMerchant(),
                multiMonth ? item.getMerchantGrossAmount() : item.getMerchantNetAmount(), item.getId());
        log.info("Settlement schedule generated: item={} merchant={} rows={} net={}",
                item.getId(), item.getMerchant().getId(), n, item.getMerchantNetAmount());
    }

    private List<LocalDate> computeProvisionalDueDates(OffsetDateTime deliveredAt, int n, boolean isCash) {
        LocalDate deliveredDate = deliveredAt.toLocalDate();
        int firstOffsetDays = isCash
                ? configsService.getInt(KEY_DUE_DAYS_CASH, 0)
                : configsService.getInt(KEY_FIRST_DUE_DAYS_INSTALLMENT, 30);
        LocalDate seq1 = deliveredDate.plusDays(firstOffsetDays);
        List<LocalDate> dates = new ArrayList<>(n);
        for (int seq = 1; seq <= n; seq++) {
            dates.add(seq1.plusMonths(seq - 1L));
        }
        return dates;
    }

    /**
     * Splits {@code total} into {@code n} row amounts with no lost fils: rows 1..n-1 get
     * {@code floor(total/n, 2)}, and the last row absorbs the remainder so the parts always sum
     * back to exactly {@code total}.
     */
    private List<BigDecimal> splitAmount(BigDecimal total, int n) {
        if (n == 1) {
            return List.of(total);
        }
        BigDecimal base = total.divide(BigDecimal.valueOf(n), 2, RoundingMode.FLOOR);
        List<BigDecimal> parts = new ArrayList<>(n);
        BigDecimal runningSum = BigDecimal.ZERO;
        for (int i = 0; i < n - 1; i++) {
            parts.add(base);
            runningSum = runningSum.add(base);
        }
        parts.add(total.subtract(runningSum));
        return parts;
    }

    // ==================== SETTLE / BULK-SETTLE / REVERSE ====================

    @Transactional
    public SettlementInstallmentResponse settleInstallment(UUID installmentId, UUID actorUserId,
                                                             String externalRef, String note) {
        SettlementInstallment row = findInstallmentOrThrow(installmentId);
        if (row.getStatus() == InstallmentRowStatus.SETTLED) {
            log.warn("Settle rejected (already settled): installment={} actor={}", installmentId, actorUserId);
            throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.SETTLEMENT_ALREADY_SETTLED,
                    "This installment is already settled");
        }
        requireLowestPending(row);

        User actor = loadActor(actorUserId);
        finalizeInstallmentPayout(row);

        Settlement batch = settlementRepository.save(Settlement.builder()
                .merchant(row.getMerchant())
                .amount(row.getAmount())
                .type(settlementTypeLabel(row.getOrderItem()))
                .status(SettlementStatus.COMPLETED)
                .initiatedBy(actor)
                .externalRef(externalRef)
                .build());

        return applySettle(row, actor, batch, note, externalRef);
    }

    @Transactional
    public List<SettlementInstallmentResponse> bulkSettle(List<UUID> installmentIds, UUID actorUserId,
                                                            String externalRef) {
        User actor = loadActor(actorUserId);
        List<SettlementInstallment> rows = settlementInstallmentRepository.findAllById(installmentIds);
        if (rows.size() != new HashSet<>(installmentIds).size()) {
            log.warn("Bulk settle rejected (installments not found): requested={} found={} actor={}",
                    installmentIds.size(), rows.size(), actorUserId);
            throw new DocStoreException(HttpStatus.NOT_FOUND, ApiErrorCodes.SETTLEMENT_INSTALLMENT_NOT_FOUND,
                    "One or more settlement installments not found");
        }
        for (SettlementInstallment row : rows) {
            if (row.getStatus() == InstallmentRowStatus.SETTLED) {
                log.warn("Bulk settle rejected (already settled): installment={} actor={}", row.getId(), actorUserId);
                throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.SETTLEMENT_ALREADY_SETTLED,
                        "Installment " + row.getId() + " is already settled");
            }
        }
        validateBulkOrdering(rows);

        Map<UUID, List<SettlementInstallment>> byMerchant = rows.stream()
                .collect(Collectors.groupingBy(r -> r.getMerchant().getId()));

        List<SettlementInstallmentResponse> results = new ArrayList<>();
        for (List<SettlementInstallment> merchantRows : byMerchant.values()) {
            merchantRows.forEach(this::finalizeInstallmentPayout);
            Merchant merchant = merchantRows.get(0).getMerchant();
            BigDecimal batchTotal = merchantRows.stream()
                    .map(SettlementInstallment::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            Settlement batch = settlementRepository.save(Settlement.builder()
                    .merchant(merchant)
                    .amount(batchTotal)
                    .type(batchTypeLabel(merchantRows))
                    .status(SettlementStatus.COMPLETED)
                    .initiatedBy(actor)
                    .externalRef(externalRef)
                    .build());

            merchantRows.sort(Comparator.comparing((SettlementInstallment r) -> r.getOrderItem().getId())
                    .thenComparingInt(SettlementInstallment::getSeq));
            for (SettlementInstallment row : merchantRows) {
                results.add(applySettle(row, actor, batch, null, externalRef));
            }
            log.info("Bulk settle batch completed: batch={} merchant={} rows={} total={} actor={} externalRef={}",
                    batch.getId(), merchant.getId(), merchantRows.size(), batchTotal, actorUserId, externalRef);
        }
        return results;
    }

    @Transactional
    public SettlementInstallmentResponse reverseInstallment(UUID installmentId, UUID actorUserId, String reason) {
        SettlementInstallment row = findInstallmentOrThrow(installmentId);
        if (row.getStatus() != InstallmentRowStatus.SETTLED) {
            log.warn("Reverse rejected (not settled): installment={} actor={}", installmentId, actorUserId);
            throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.SETTLEMENT_NOT_SETTLED,
                    "This installment has not been settled yet");
        }
        SettlementInstallment highestSettled = settlementInstallmentRepository
                .findFirstByOrderItemIdAndStatusOrderBySeqDesc(row.getOrderItem().getId(), InstallmentRowStatus.SETTLED)
                .orElse(null);
        if (highestSettled == null || !highestSettled.getId().equals(row.getId())) {
            log.warn("Reverse rejected (not the latest settled month): installment={} actor={}", installmentId, actorUserId);
            throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.SETTLEMENT_NOT_REVERSIBLE,
                    "Only the most recently settled month can be reversed");
        }

        User actor = loadActor(actorUserId);
        BigDecimal settledPayout = row.getAmount();
        Merchant merchant = row.getMerchant();
        OrderItem item = row.getOrderItem();

        row.setStatus(InstallmentRowStatus.PENDING);
        row.setSettledAt(null);
        row.setSettledBy(null);
        row.setSettlement(null);

        // Non-Financed Installment: undo the settlement-time commission deduction so a future
        // re-settle recomputes it fresh, against whatever the global rate is at that time.
        boolean isNonFinancedInstallment = item.getPaymentType() == PaymentType.INSTALLMENT
                && item.getInstallmentType() == InstallmentType.NON_FINANCED;
        if (isNonFinancedInstallment) {
            applyInstallmentCommission(row);
        }

        if (row.getSeq() == 1) {
            List<SettlementInstallment> siblings = settlementInstallmentRepository
                    .findByOrderItemIdOrderBySeqAsc(item.getId());
            if (siblings.size() > 1) {
                item.setSettlementAnchorDate(null);
                boolean isCash = item.getPaymentType() != PaymentType.INSTALLMENT;
                List<LocalDate> restored = computeProvisionalDueDates(item.getDeliveredAt(), siblings.size(), isCash);
                for (SettlementInstallment sib : siblings) {
                    if (sib.getStatus() == InstallmentRowStatus.SETTLED) {
                        continue; // guard — should never happen since only the highest settled row is reversible
                    }
                    sib.setDueDate(restored.get(sib.getSeq() - 1));
                    sib.setDateProvisional(true);
                }
                settlementInstallmentRepository.saveAll(siblings);
            }
        }
        settlementInstallmentRepository.save(row);

        recomputeItemSettlementStatus(item);
        orderItemRepository.save(item);

        // Move the settled net payout back out of available, and restore the full original gross
        // amount to pending (undoing exactly what moveToAvailableOnSettle did).
        walletService.reverseAvailableToPending(merchant, settledPayout, row.getGrossAmount(), row.getId());

        settlementEventRepository.save(SettlementEvent.builder()
                .installment(row)
                .action(SettlementEventAction.REVERSE)
                .amount(settledPayout)
                .actor(actor)
                .reason(reason)
                .build());

        log.warn("Installment settlement reversed: installment={} item={} merchant={} amount={} actor={} reason='{}'",
                installmentId, item.getId(), merchant.getId(), settledPayout, actorUserId, reason);
        return toInstallmentResponse(row);
    }

    /**
     * Non-Financed Installment rows carry no frozen commission — {@code amount} still equals
     * {@code grossAmount} at this point. Deducts the commission at whatever the global rate
     * currently is, against this single monthly payment, and freezes the result onto the row.
     * A no-op (returns {@code row.getAmount()} unchanged) for every other row type, whose
     * commission was already fixed at order-creation time.
     *
     * <p>Must run before the {@link Settlement} payout-batch record is created, so the batch
     * total reflects the real payout rather than the pre-commission gross amount.
     */
    private BigDecimal finalizeInstallmentPayout(SettlementInstallment row) {
        OrderItem item = row.getOrderItem();
        boolean isNonFinancedInstallment = item.getPaymentType() == PaymentType.INSTALLMENT
                && item.getInstallmentType() == InstallmentType.NON_FINANCED;
        if (!isNonFinancedInstallment) {
            return row.getAmount();
        }
        applyInstallmentCommission(row);
        return row.getAmount();
    }

    /** Commission = current global rate % of this row's installment gross; amount = gross - commission. */
    private void applyInstallmentCommission(SettlementInstallment row) {
        BigDecimal rate = configsService.getBigDecimal(KEY_RATE_INSTALLMENT_36, new BigDecimal("8"));
        BigDecimal commission = row.getGrossAmount().multiply(rate)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        row.setCommissionShare(commission);
        row.setAmount(row.getGrossAmount().subtract(commission));
    }

    private SettlementInstallmentResponse applySettle(SettlementInstallment row, User actor, Settlement batch,
                                                        String note, String externalRef) {
        OrderItem item = row.getOrderItem();

        row.setStatus(InstallmentRowStatus.SETTLED);
        row.setSettledAt(OffsetDateTime.now());
        row.setSettledBy(actor);
        row.setSettlement(batch);
        row.setDateProvisional(false);
        settlementInstallmentRepository.save(row);
        if (row.getSeq() == 1) {
            List<SettlementInstallment> siblings = settlementInstallmentRepository
                    .findByOrderItemIdOrderBySeqAsc(item.getId());
            if (siblings.size() > 1) {
                LocalDate anchor = row.getSettledAt().toLocalDate();
                item.setSettlementAnchorDate(anchor);
                for (SettlementInstallment sib : siblings) {
                    if (sib.getSeq() == 1) {
                        continue;
                    }
                   // sib.setDueDate(anchor.plusMonths(sib.getSeq() - 1L));
                    sib.setDateProvisional(false);
                }
                settlementInstallmentRepository.saveAll(siblings);
            }
        }

        recomputeItemSettlementStatus(item);
        orderItemRepository.save(item);

        // Pending balance was credited with the full gross amount on delivery; clear that full
        // amount out of pending, but only move the (possibly commission-reduced) net payout into
        // available — the difference, if any, is the company's commission and simply isn't
        // carried forward into the merchant's available balance.
        walletService.moveToAvailableOnSettle(row.getMerchant(), row.getGrossAmount(), row.getAmount(), row.getId());

        settlementEventRepository.save(SettlementEvent.builder()
                .installment(row)
                .action(SettlementEventAction.SETTLE)
                .amount(row.getAmount())
                .actor(actor)
                .reason(note)
                .externalRef(externalRef)
                .build());

        log.info("Installment settled: installment={} item={} seq={} merchant={} gross={} payout={} actor={}",
                row.getId(), item.getId(), row.getSeq(), row.getMerchant().getId(),
                row.getGrossAmount(), row.getAmount(), actor.getId());
        return toInstallmentResponse(row);
    }

    private void requireLowestPending(SettlementInstallment row) {
        SettlementInstallment lowestPending = settlementInstallmentRepository
                .findFirstByOrderItemIdAndStatusOrderBySeqAsc(row.getOrderItem().getId(), InstallmentRowStatus.PENDING)
                .orElse(null);
        if (lowestPending == null || !lowestPending.getId().equals(row.getId())) {
            log.warn("Settle rejected (out of order): installment={} item={} seq={}",
                    row.getId(), row.getOrderItem().getId(), row.getSeq());
            throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.SETTLEMENT_OUT_OF_ORDER,
                    "Earlier months must be settled first for this item");
        }
    }

    /** Ensures every item represented in {@code rows} has its selected seqs as an exact prefix
     *  of that item's currently-pending rows — i.e. no month is settled before an earlier one. */
    private void validateBulkOrdering(List<SettlementInstallment> rows) {
        Map<UUID, List<SettlementInstallment>> byItem = rows.stream()
                .collect(Collectors.groupingBy(r -> r.getOrderItem().getId()));
        for (Map.Entry<UUID, List<SettlementInstallment>> e : byItem.entrySet()) {
            List<SettlementInstallment> requested = e.getValue().stream()
                    .sorted(Comparator.comparingInt(SettlementInstallment::getSeq))
                    .toList();
            List<SettlementInstallment> pending = settlementInstallmentRepository
                    .findByOrderItemIdOrderBySeqAsc(e.getKey()).stream()
                    .filter(r -> r.getStatus() == InstallmentRowStatus.PENDING)
                    .toList();
            if (requested.size() > pending.size()) {
                throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.SETTLEMENT_OUT_OF_ORDER,
                        "Selected months exceed the pending schedule for item " + e.getKey());
            }
            for (int i = 0; i < requested.size(); i++) {
                if (!requested.get(i).getId().equals(pending.get(i).getId())) {
                    throw new DocStoreException(HttpStatus.CONFLICT, ApiErrorCodes.SETTLEMENT_OUT_OF_ORDER,
                            "Months must be settled in order (earliest first) for item " + e.getKey());
                }
            }
        }
    }

    private void recomputeItemSettlementStatus(OrderItem item) {
        long total = settlementInstallmentRepository.countByOrderItemId(item.getId());
        long settled = settlementInstallmentRepository
                .countByOrderItemIdAndStatus(item.getId(), InstallmentRowStatus.SETTLED);
        if (settled == 0) {
            item.setSettlementStatus(ItemSettlementStatus.PENDING);
        } else if (settled == total) {
            item.setSettlementStatus(ItemSettlementStatus.SETTLED);
        } else {
            item.setSettlementStatus(ItemSettlementStatus.PARTIALLY_SETTLED);
        }
    }

    private String settlementTypeLabel(OrderItem item) {
        if (item.getPaymentType() == PaymentType.CARD) {
            return "CASH";
        }
        return item.getInstallmentType() == InstallmentType.FINANCED ? "MONTHLY_10" : "MONTHLY_36";
    }

    private String batchTypeLabel(List<SettlementInstallment> rows) {
        Set<String> labels = rows.stream()
                .map(r -> settlementTypeLabel(r.getOrderItem()))
                .collect(Collectors.toSet());
        return labels.size() == 1 ? labels.iterator().next() : "MIXED";
    }

    private SettlementInstallment findInstallmentOrThrow(UUID id) {
        return settlementInstallmentRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND,
                        ApiErrorCodes.SETTLEMENT_INSTALLMENT_NOT_FOUND, "Settlement installment not found: " + id));
    }

    private User loadActor(UUID actorUserId) {
        return userRepository.findById(actorUserId)
                .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND,
                        ApiErrorCodes.USER_NOT_FOUND, "User not found: " + actorUserId));
    }

    // ==================== SUMMARIES ====================

    /**
     * Both summaries are computed entirely from the settlement schedule
     * (SettlementInstallment rows), never from OrderItem totals.
     *
     * <p>The schedule only exists for DELIVERED items, so mixing the two
     * sources — as this used to do — made "total" cover every non-cancelled
     * order item while "settled" only covered delivered ones. The difference
     * (undelivered / NOT_ELIGIBLE items, which have no schedule and cannot be
     * settled) leaked into "unsettled", so the tile never reached zero even
     * with an empty worklist. Summing settled and pending over the same rows
     * keeps total == settled + unsettled exact by construction.
     */
    @Transactional(readOnly = true)
    public MerchantSettlementSummaryResponse getMerchantSummary(UUID merchantId) {
        BigDecimal settledNet = settlementInstallmentRepository.sumSettledMerchantAmount(merchantId);
        BigDecimal pendingNet = settlementInstallmentRepository.sumPendingMerchantAmount(merchantId);
        BigDecimal settledCommission = settlementInstallmentRepository.sumSettledCommission(merchantId);
        BigDecimal pendingCommission = settlementInstallmentRepository.sumPendingCommission(merchantId);

        BigDecimal net = settledNet.add(pendingNet);
        BigDecimal commission = settledCommission.add(pendingCommission);

        return MerchantSettlementSummaryResponse.builder()
                .totalGross(net.add(commission))
                .totalCommission(commission)
                .totalNet(net)
                .settledAmount(settledNet)
                .unsettledAmount(pendingNet)
                .currency("IQD")
                .build();
    }

    @Transactional(readOnly = true)
    public AdminSettlementSummaryResponse getAdminSummary(UUID merchantId) {
        BigDecimal settledNet = settlementInstallmentRepository.sumSettledMerchantAmount(merchantId);
        BigDecimal pendingNet = settlementInstallmentRepository.sumPendingMerchantAmount(merchantId);
        BigDecimal settledCommission = settlementInstallmentRepository.sumSettledCommission(merchantId);
        BigDecimal pendingCommission = settlementInstallmentRepository.sumPendingCommission(merchantId);

        BigDecimal net = settledNet.add(pendingNet);
        BigDecimal commission = settledCommission.add(pendingCommission);
        BigDecimal gross = net.add(commission);
        BigDecimal settledGross = settledNet.add(settledCommission);

        return AdminSettlementSummaryResponse.builder()
                .sales(SettlementAmountBlock.of(gross, settledGross))
                .commission(SettlementAmountBlock.of(commission, settledCommission))
                .payouts(SettlementAmountBlock.of(net, settledNet))
                .currency("IQD")
                .build();
    }

    // ==================== LISTINGS ====================

    @Transactional(readOnly = true)
    public Page<SettlementItemResponse> searchItems(UUID merchantId, ItemSettlementStatus settlementStatus,
                                                      PaymentType paymentType,
                                                      com.qicard.docstore.modules.wallet.enums.FinancedType financedType,
                                                      UUID orderId,
                                                      OffsetDateTime from, OffsetDateTime to, boolean deliveryDateFilter, String q,
                                                      Pageable pageable) {
        String qLikePattern = (q == null || q.isBlank()) ? null : "%" + q.trim().toLowerCase() + "%";
        String financedTypeName = financedType == null ? null : financedType.name();
        return orderItemRepository
                .searchSettlementItems(merchantId, settlementStatus, paymentType, financedTypeName, orderId, from, to, deliveryDateFilter,qLikePattern, pageable);
    }

    @Transactional(readOnly = true)
    public List<SettlementInstallmentResponse> getInstallmentsForItem(UUID orderItemId) {
        return settlementInstallmentRepository.findByOrderItemIdOrderBySeqAsc(orderItemId).stream()
                .map(this::toInstallmentResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<SettlementInstallmentResponse> getDueWorklist(UUID merchantId, InstallmentRowStatus status,
                                                                LocalDate dueBefore, Pageable pageable) {
        Page<SettlementInstallment> page = merchantId != null
                ? settlementInstallmentRepository.findByMerchantIdAndStatusAndDueDateLessThanEqual(
                        merchantId, status, dueBefore, pageable)
                : settlementInstallmentRepository.findByStatusAndDueDateLessThanEqual(status, dueBefore, pageable);
        return page.map(this::toInstallmentResponse);
    }

    /**
     * Flat cross-merchant installment list for a due-date range, each row flagged with
     * {@code earlierUnsettled} — the same item's still-PENDING rows with a lower seq — so the
     * admin UI can show "these months block this one" before attempting to settle, instead of
     * discovering it only from a rejected bulk-settle call. Memoizes the per-item lookup since a
     * page can contain several rows for the same NON_FINANCED item.
     */
    @Transactional(readOnly = true)
    public Page<SettlementInstallmentWorklistResponse> searchDueInstallments(
            UUID merchantId, InstallmentRowStatus status, LocalDate dueAfter, LocalDate dueBefore, Pageable pageable) {
        Page<SettlementInstallmentWorklistResponse> page = settlementInstallmentRepository
                .searchDueInstallments(merchantId, status, dueAfter, dueBefore, pageable);

        Map<UUID, List<SettlementInstallmentResponse>> pendingByItem = new HashMap<>();
        for (SettlementInstallmentWorklistResponse row : page.getContent()) {
            List<SettlementInstallmentResponse> pending = pendingByItem.computeIfAbsent(row.getOrderItemId(),
                    itemId -> settlementInstallmentRepository.findByOrderItemIdOrderBySeqAsc(itemId).stream()
                            .filter(r -> r.getStatus() == InstallmentRowStatus.PENDING)
                            .map(this::toInstallmentResponse)
                            .toList());
            row.setEarlierUnsettled(pending.stream().filter(p -> p.getSeq() < row.getSeq()).toList());
        }
        return page;
    }

    // ==================== MAPPING ====================

    private SettlementInstallmentResponse toInstallmentResponse(SettlementInstallment row) {
        return SettlementInstallmentResponse.builder()
                .id(row.getId())
                .orderItemId(row.getOrderItem().getId())
                .seq(row.getSeq())
                .dueDate(row.getDueDate())
                .isDateProvisional(row.isDateProvisional())
                .amount(row.getAmount())
                .grossAmount(row.getGrossAmount())
                .commissionShare(row.getCommissionShare())
                .status(row.getStatus())
                .settledAt(row.getSettledAt())
                .build();
    }
}
