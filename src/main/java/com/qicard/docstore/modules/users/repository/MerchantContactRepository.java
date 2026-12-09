package com.qicard.docstore.modules.users.repository;

import com.qicard.docstore.modules.users.entity.MerchantContact;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MerchantContactRepository extends JpaRepository<MerchantContact, UUID> {

    Optional<MerchantContact> findByMerchantId(UUID merchantId);
}