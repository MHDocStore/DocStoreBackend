package com.qicard.docstore.modules.wallet.entity;

import com.qicard.docstore.modules.orders.entity.OrderItem;
import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.wallet.enums.InstallmentRowStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * One payable row in an {@link OrderItem}'s company→merchant settlement schedule.
 *
 * <p>Every DELIVERED order item gets 1 row (CARD / 10-months installment) or N rows
 * (36-months installment, one per month). This is the single source of truth for both the
 * merchant and admin "settled vs unsettled" dashboards and for the month-by-month installment
 * view — there is no special-casing per payment type downstream of this table.
 *
 * <p>Due dates for rows after seq 1 are PROVISIONAL until row 1 is actually settled — at that
 * point they are anchored to row 1's real settlement date (see {@code isDateProvisional} and
 * {@link com.qicard.docstore.modules.wallet.services.SettlementService}).
 */
@Entity
@Table(
        name = "settlement_installments",
        uniqueConstraints = @UniqueConstraint(name = "uq_settlement_installment_item_seq",
                columnNames = {"order_item_id", "seq"}),
        indexes = {
                @Index(name = "idx_settlement_installments_merchant", columnList = "merchant_id, status, due_date"),
                @Index(name = "idx_settlement_installments_item", columnList = "order_item_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SettlementInstallment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_item_id", nullable = false)
    private OrderItem orderItem;

    /** Denormalized from orderItem.merchant — lets merchant-scoped queries avoid a join. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "merchant_id", nullable = false)
    private Merchant merchant;

    /** 1-based position in the schedule. Rows must be settled in order (seq 1, then 2, ...). */
    @Column(name = "seq", nullable = false)
    private int seq;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    /**
     * True until seq 1 of this item's schedule is settled — at that point every row's due_date
     * is recomputed from the real settlement date of seq 1 and this flips to false.
     * Always false for single-row schedules (CARD / FINANCED) once seq 1 is settled.
     */
    @Column(name = "is_date_provisional", nullable = false)
    @Builder.Default
    private boolean dateProvisional = false;

    /**
     * Merchant's payout for this row. For CARD/Financed-Installment rows this is fixed at
     * schedule-generation time (commission was already frozen at order creation). For
     * Non-Financed Installment rows it equals {@code grossAmount} until the row is actually
     * settled, at which point it is reduced by the commission computed then (see
     * {@code SettlementService.applySettle}).
     */
    @Column(name = "amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    /**
     * Original, never-mutated monthly amount billed for this row — used to correctly reverse the
     * merchant's pending wallet balance regardless of whether {@code amount} was later reduced by
     * a settlement-time commission deduction.
     */
    @Column(name = "gross_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal grossAmount;

    /**
     * Company's commission share for this row. Frozen at schedule-generation time for
     * CARD/Financed-Installment rows; zero until settled, then set from the current global rate,
     * for Non-Financed Installment rows.
     */
    @Column(name = "commission_share", nullable = false, precision = 14, scale = 2)
    private BigDecimal commissionShare;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private InstallmentRowStatus status = InstallmentRowStatus.PENDING;

    @Column(name = "settled_at")
    private OffsetDateTime settledAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "settled_by")
    private User settledBy;

    /** The payout batch this row was settled as part of — nullable until settled. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "settlement_id")
    private Settlement settlement;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
