package com.qicard.docstore.modules.auth.repository;

import com.qicard.docstore.modules.auth.entity.OtpRateLimit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface OtpRateLimitRepository extends JpaRepository<OtpRateLimit, UUID> {

    /**
     * Looks up the rate-limit record for a given phone number.
     * Returns empty if this is the first OTP request from this phone.
     */
    Optional<OtpRateLimit> findByPhone(String phone);
}
