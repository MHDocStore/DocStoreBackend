// CaptainRepository.java
package com.qicard.docstore.modules.users.repository;

import com.qicard.docstore.modules.users.entity.Captain;
import com.qicard.docstore.modules.users.entity.Merchant;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface CaptainRepository extends JpaRepository<Captain, UUID> {

    /**
     * Find all captains associated with a specific merchant
     * Using the unidirectional relationship: Merchant.captains
     */
    @Query(value = "SELECT c.* FROM captains c WHERE c.phone = ANY(" +
            "SELECT unnest(m.captains_phones) FROM merchants m WHERE m.id = :merchantId" +
            ")", nativeQuery = true)
    List<Captain> findCaptainsByMerchantId(@Param("merchantId") UUID merchantId);

    /**
     * Find captain by phone number
     */
    java.util.Optional<Captain> findByPhone(String phone);

    boolean existsByPhone(String phone);
}