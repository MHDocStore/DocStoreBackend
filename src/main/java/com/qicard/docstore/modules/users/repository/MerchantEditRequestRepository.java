package com.qicard.docstore.modules.users.repository;

import com.qicard.docstore.modules.users.entity.MerchantEditRequest;
import com.qicard.docstore.modules.users.enums.MerchantEditRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MerchantEditRequestRepository extends JpaRepository<MerchantEditRequest, UUID> {

    Optional<MerchantEditRequest> findByMerchantIdAndStatusAndDeletedAtIsNull(UUID merchantId, MerchantEditRequestStatus status);

    Optional<MerchantEditRequest> findByIdAndMerchantIdAndDeletedAtIsNull(UUID id, UUID merchantId);

    List<MerchantEditRequest> findByStatusAndDeletedAtIsNullOrderByCreatedAtAsc(MerchantEditRequestStatus status);
}
