package com.qicard.docstore.modules.wallet.entity;

import com.qicard.docstore.modules.wallet.enums.LedgerEntryType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Append-only financial ledger — never update or delete rows.
 * Uniqueness on (reference_id, reference_type, type) prevents duplicate entries
 * for the same business event (idempotency guard).
 */
@Entity
@Table(
    name = "wallet_ledger",
    uniqueConstraints = @UniqueConstraint(
        name = "idx_wallet_ledger_idempotency",
        columnNames = {"reference_id", "reference_type", "type"}
    )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WalletLedger {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false)
    private Wallet wallet;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private LedgerEntryType type;

    /** Always positive — direction is conveyed by {@code type}. */
    @Column(name = "amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    /**
     * UUID of the business object that caused this entry
     * (Order, Settlement, InstallmentSchedule, etc.).
     */
    @Column(name = "reference_id", nullable = false)
    private UUID referenceId;

    /**
     * Discriminator for reference_id — one of: 'ORDER', 'SETTLEMENT', 'INSTALLMENT'.
     */
    @Column(name = "reference_type", nullable = false)
    private String referenceType;

    /** Running wallet balance immediately after this entry was applied. */
    @Column(name = "balance_after", nullable = false, precision = 14, scale = 2)
    private BigDecimal balanceAfter;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
