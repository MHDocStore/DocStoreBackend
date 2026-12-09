package com.qicard.docstore.modules.wallet.repository;

import com.qicard.docstore.modules.wallet.entity.Wallet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface WalletRepository extends JpaRepository <Wallet, UUID> {

    Optional<Wallet> findByMerchantId(UUID merchantId);
}
