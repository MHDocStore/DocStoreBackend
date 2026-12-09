package com.qicard.docstore.modules.auth.repository;

import com.qicard.docstore.modules.auth.entity.Session;
import jakarta.validation.constraints.NotBlank;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SessionRepository extends JpaRepository<Session, UUID> {


    Optional<Session> findByRefreshTokenHashAndDeviceId(String refreshTokenHash, String deviceId);

    @Modifying
    @Query("UPDATE Session s SET s.revoked = true WHERE s.id = :id")
    void revokeAllByUserId(UUID id);

    Optional<Session> findByRefreshTokenHash(String hash);

    @Modifying
    @Query("UPDATE Session s SET s.revoked = true WHERE s.refreshTokenHash = :refreshTokenHash")
    void revokeByRefreshTokenHash(String refreshTokenHash);

    @Modifying
    @Query("DELETE FROM Session s WHERE s.user.id = :userId")
    void deleteAllByUserId(@Param("userId") UUID userId);
}
