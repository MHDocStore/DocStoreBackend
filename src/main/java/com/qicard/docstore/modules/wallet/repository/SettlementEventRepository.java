package com.qicard.docstore.modules.wallet.repository;

import com.qicard.docstore.modules.wallet.entity.SettlementEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface SettlementEventRepository extends JpaRepository<SettlementEvent, UUID> {

    List<SettlementEvent> findByInstallmentIdOrderByCreatedAtDesc(UUID installmentId);
}
