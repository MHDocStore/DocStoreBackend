package com.qicard.docstore.modules.wallet.services;

import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.wallet.entity.Wallet;
import com.qicard.docstore.modules.wallet.entity.WalletLedger;
import com.qicard.docstore.modules.wallet.enums.LedgerEntryType;
import com.qicard.docstore.modules.wallet.repository.WalletLedgerRepository;
import com.qicard.docstore.modules.wallet.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Owns the merchant {@link Wallet} balances and its append-only {@link WalletLedger}.
 *
 * <p>IMPORTANT: the wallet is an audit/statement view, not the source of truth for the
 * settlement dashboards — {@code SettlementService} computes the 3 tiles directly from
 * order_items / settlement_installments. This class exists to power the merchant's
 * "المحفظة الرقمية" (available / pending balance) screen and transaction statement, and is kept
 * in lockstep with settlement events by {@code SettlementService} inside the same transaction.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WalletService {

    private static final String REF_TYPE_ORDER_ITEM = "ORDER_ITEM";
    private static final String REF_TYPE_SETTLEMENT_INSTALLMENT = "SETTLEMENT_INSTALLMENT";
    private static final String REF_TYPE_SETTLEMENT_INSTALLMENT_REVERSAL = "SETTLEMENT_INSTALLMENT_REVERSAL";

    private final WalletRepository walletRepository;
    private final WalletLedgerRepository walletLedgerRepository;

    /** Returns the merchant's wallet, creating an empty one on first use. */
    @Transactional
    public Wallet getOrCreateWallet(Merchant merchant) {
        return walletRepository.findByMerchantId(merchant.getId())
                .orElseGet(() -> {
                    Wallet wallet = Wallet.builder()
                            .merchant(merchant)
                            .availableBalance(BigDecimal.ZERO)
                            .pendingBalance(BigDecimal.ZERO)
                            .build();
                    log.info("Wallet created for merchant {}", merchant.getId());
                    return walletRepository.save(wallet);
                });
    }

    /**
     * Called once per order item, when it first becomes DELIVERED and its settlement schedule is
     * generated — the merchant's net share moves into "pending" (owed, not yet settled).
     * Idempotent: a duplicate call for the same orderItemId is a no-op.
     */
    @Transactional
    public void creditPendingOnDelivery(Merchant merchant, BigDecimal amount, UUID orderItemId) {
        if (walletLedgerRepository.existsByReferenceIdAndReferenceTypeAndType(
                orderItemId, REF_TYPE_ORDER_ITEM, LedgerEntryType.CREDIT)) {
            log.warn("Wallet already credited pending for order item {} — skipping", orderItemId);
            return;
        }
        Wallet wallet = getOrCreateWallet(merchant);
        wallet.setPendingBalance(wallet.getPendingBalance().add(amount));
        walletRepository.save(wallet);

        log.info("Wallet pending credit: merchant={} orderItem={} amount={} pendingAfter={}",
                merchant.getId(), orderItemId, amount, wallet.getPendingBalance());
        appendLedgerEntry(wallet, LedgerEntryType.CREDIT, amount,
                "Order item delivered — net amount owed pending settlement",
                orderItemId, REF_TYPE_ORDER_ITEM);
    }

    /**
     * Called when a settlement installment row is settled — its share moves from pending to
     * available for withdrawal.
     *
     * <p>{@code pendingToRemove} and {@code availableToAdd} differ for Non-Financed Installment
     * rows, whose commission is only deducted at this exact moment (see
     * {@code SettlementService.finalizeInstallmentPayout}): the full gross amount that was
     * credited to pending on delivery is cleared, but only the (commission-reduced) net payout is
     * added to available — the difference is the company's commission and is not carried forward.
     * For every other row type the two amounts are equal, matching the previous behaviour.
     */
    @Transactional
    public void moveToAvailableOnSettle(Merchant merchant, BigDecimal pendingToRemove, BigDecimal availableToAdd,
                                         UUID installmentId) {
        Wallet wallet = getOrCreateWallet(merchant);
        wallet.setPendingBalance(wallet.getPendingBalance().subtract(pendingToRemove).max(BigDecimal.ZERO));
        wallet.setAvailableBalance(wallet.getAvailableBalance().add(availableToAdd));
        walletRepository.save(wallet);

        log.info("Wallet settle: merchant={} installment={} pending-={} available+={} pendingAfter={} availableAfter={}",
                merchant.getId(), installmentId, pendingToRemove, availableToAdd,
                wallet.getPendingBalance(), wallet.getAvailableBalance());
        appendLedgerEntry(wallet, LedgerEntryType.CREDIT, availableToAdd,
                "Settlement installment settled — moved to available balance",
                installmentId, REF_TYPE_SETTLEMENT_INSTALLMENT);
    }

    /**
     * Called when a settled installment row is reversed — undoes the pending→available move.
     * {@code availableToRemove} is the net payout that was added to available on settle;
     * {@code pendingToRestore} is the full gross amount to give back to pending (see
     * {@link #moveToAvailableOnSettle}).
     */
    @Transactional
    public void reverseAvailableToPending(Merchant merchant, BigDecimal availableToRemove, BigDecimal pendingToRestore,
                                           UUID installmentId) {
        Wallet wallet = getOrCreateWallet(merchant);
        wallet.setAvailableBalance(wallet.getAvailableBalance().subtract(availableToRemove).max(BigDecimal.ZERO));
        wallet.setPendingBalance(wallet.getPendingBalance().add(pendingToRestore));
        walletRepository.save(wallet);

        log.warn("Wallet settlement reversed: merchant={} installment={} available-={} pending+={} pendingAfter={} availableAfter={}",
                merchant.getId(), installmentId, availableToRemove, pendingToRestore,
                wallet.getPendingBalance(), wallet.getAvailableBalance());
        appendLedgerEntry(wallet, LedgerEntryType.DEBIT, availableToRemove,
                "Settlement installment reversed — moved back to pending balance",
                installmentId, REF_TYPE_SETTLEMENT_INSTALLMENT_REVERSAL);
    }

    private void appendLedgerEntry(Wallet wallet, LedgerEntryType type, BigDecimal amount,
                                    String description, UUID referenceId, String referenceType) {
        BigDecimal balanceAfter = wallet.getAvailableBalance().add(wallet.getPendingBalance());
        WalletLedger entry = WalletLedger.builder()
                .wallet(wallet)
                .type(type)
                .amount(amount)
                .description(description)
                .referenceId(referenceId)
                .referenceType(referenceType)
                .balanceAfter(balanceAfter)
                .build();
        walletLedgerRepository.save(entry);
    }
}
