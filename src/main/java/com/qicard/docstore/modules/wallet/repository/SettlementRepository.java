package com.qicard.docstore.modules.wallet.repository;

import com.qicard.docstore.modules.wallet.entity.Settlement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/**
 * A {@link Settlement} row is a payout batch — created when the admin settles one or more
 * {@link com.qicard.docstore.modules.wallet.entity.SettlementInstallment} rows together (single
 * settle or bulk-settle). Individual installments point back at it via settlement_id.
 */
@Repository
public interface SettlementRepository extends JpaRepository<Settlement, UUID> {
}
