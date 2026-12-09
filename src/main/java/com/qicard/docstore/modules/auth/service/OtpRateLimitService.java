package com.qicard.docstore.modules.auth.service;

import com.qicard.docstore.common.exceptions.OtpRateLimitExceededException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Rate limiter: 5 hits per 10-minute window per key (phone, username, or "verify:<otpId>").
 *
 * Each counter update is atomic and runs in a new transaction, so the count survives
 * a failed login and is isolated from the caller's transaction.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OtpRateLimitService {

    private static final int  MAX_ATTEMPTS   = 5;
    private static final long WINDOW_SECONDS = 10 * 60L; // 10 minutes

    // Use "your_schema.otp_rate_limits" if the table is not in the public schema.
    private static final String TABLE = "otp_rate_limits";

    private final JdbcClient jdbc;

    /** Normalizes a phone/username so "0770 123" and "0770123" share one counter. */
    public static String key(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void checkAndIncrement(String key) {
        // ~2% of calls: remove expired counters (no scheduled job needed)
        if (ThreadLocalRandom.current().nextInt(50) == 0) {
            jdbc.sql("DELETE FROM %s WHERE window_start < now() - (:w * interval '1 second')".formatted(TABLE))
                    .param("w", (double) WINDOW_SECONDS)
                    .update();
        }

        Integer attempts = jdbc.sql("""
                INSERT INTO %s AS t (id, phone, attempt_count, window_start)
                VALUES (:id, :key, 1, now())
                ON CONFLICT (phone) DO UPDATE SET
                  attempt_count = CASE WHEN t.window_start < now() - (:w * interval '1 second')
                                        THEN 1 ELSE t.attempt_count + 1 END,
                  window_start = CASE WHEN t.window_start < now() - (:w * interval '1 second')
                                      THEN now() ELSE t.window_start END
                RETURNING attempt_count
                """.formatted(TABLE))
                .param("id", UUID.randomUUID())
                .param("key", key)
                .param("w", (double) WINDOW_SECONDS)
                .query(Integer.class)
                .single();

        if (attempts > MAX_ATTEMPTS) {
            log.warn("OTP rate limit exceeded: key=***{} attempts={} (max {} per {}s)",
                    key.length() > 4 ? key.substring(key.length() - 4) : key,
                    attempts, MAX_ATTEMPTS, WINDOW_SECONDS);
            throw new OtpRateLimitExceededException("rate-limited", 60);   // no phone in the message
        }
    }

    public long getRemainingLockoutSeconds(String phone) {
        return 0;
    }

    // Unused here; delete after checking nothing references it:
    //   Select-String -Path src -Pattern 'RateLimitExceededException' -Recurse
    public static class RateLimitExceededException extends RuntimeException {
        public RateLimitExceededException(String message) {
            super(message);
        }
    }
}
