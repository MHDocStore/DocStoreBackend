package com.qicard.docstore.modules.wallet.repository;

import com.qicard.docstore.modules.wallet.entity.WalletLedger;
import com.qicard.docstore.modules.wallet.enums.LedgerEntryType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface WalletLedgerRepository extends JpaRepository<WalletLedger, UUID> {

    /**
     * Used for idempotency checks before writing a ledger entry.
     * Prevents double-crediting or double-debiting on duplicate webhook calls.
     */
    boolean existsByReferenceIdAndReferenceTypeAndType(
            String referenceId,
            String referenceType,
            LedgerEntryType type
    );

    /**
     * Correctly-typed idempotency check — referenceId on {@link WalletLedger} is a UUID, not a
     * String. Use this one; the String overload above predates this and is unused.
     */
    boolean existsByReferenceIdAndReferenceTypeAndType(
            java.util.UUID referenceId,
            String referenceType,
            LedgerEntryType type
    );
}
