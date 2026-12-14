package com.qicard.docstore.modules.users.repository;

import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.common.enums.KycStatus;
import com.qicard.docstore.modules.installments.enums.InstallmentType;
import com.qicard.docstore.modules.users.enums.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface MerchantRepository extends JpaRepository<Merchant, UUID> {

    Optional<Merchant> findByUserId(UUID userId);

    boolean existsByIdmsAccountRef(String idmsAccountRef);

    boolean existsByIdmsAccountRefAndIdNot(String idmsAccountRef, UUID merchantId);

    @Query("""
            SELECT m FROM Merchant m
            JOIN m.user u
            WHERE (:kycStatus   IS NULL OR m.kycStatus       = :kycStatus)
              AND (:governorate  IS NULL OR m.governorate     = :governorate)
              AND (u.deletedAt IS NULL)
            """)
    Page<Merchant> findAllFiltered(
            @Param("kycStatus")       KycStatus       kycStatus,
            @Param("governorate")     String          governorate,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "user.profile"})
    @Query("""
            SELECT m FROM Merchant m
            JOIN m.user u
            WHERE u.status = :userStatus
              AND u.deletedAt IS NULL
            """)
    Page<Merchant> findDoctorCatalog(
            @Param("kycStatus") KycStatus kycStatus,
            @Param("userStatus") UserStatus userStatus,
            Pageable pageable
    );
}
