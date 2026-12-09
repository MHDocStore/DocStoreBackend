package com.qicard.docstore.modules.auth.repository;

import com.qicard.docstore.modules.auth.entity.LoginOtp;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface LoginOtpRepository extends JpaRepository<LoginOtp, UUID> {
    @Modifying
    @Query("UPDATE LoginOtp l SET l.used = true WHERE id = :id")
    void markAllUsedByUserId(UUID id);

    @EntityGraph(attributePaths = {"user"})
    Optional<LoginOtp> findBySessionTokenHash(String sessionHash);
}
