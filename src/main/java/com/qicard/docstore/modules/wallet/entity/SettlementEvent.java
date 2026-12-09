package com.qicard.docstore.modules.wallet.entity;

import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.wallet.enums.SettlementEventAction;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Append-only audit trail for settle/reverse actions on a {@link SettlementInstallment}.
 *
 * <p>Deliberately kept separate from the installment row itself: reversing an installment wipes
 * its {@code settled_*} fields, but the finance officer's receipt/audit log must still show that
 * the settle (and the reversal) happened. Never update or delete rows here.
 */
@Entity
@Table(name = "settlement_events",
        indexes = @Index(name = "idx_settlement_events_installment", columnList = "installment_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SettlementEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "installment_id", nullable = false)
    private SettlementInstallment installment;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false)
    private SettlementEventAction action;

    @Column(name = "amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_user_id", nullable = false)
    private User actor;

    /** Mandatory for REVERSE, optional note for SETTLE. */
    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    /** External bank/transfer reference — carried over from the settle action. */
    @Column(name = "external_ref")
    private String externalRef;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
