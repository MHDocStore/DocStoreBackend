package com.qicard.docstore.modules.auth.service;

import com.qicard.docstore.modules.auth.entity.Session;
import com.qicard.docstore.modules.auth.repository.SessionRepository;
import com.qicard.docstore.modules.users.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SessionService {
    private final SessionRepository sessionRepo;

    public void createSession(User user, String refreshHash, String deviceId, OffsetDateTime expiresAt, String userAgent, UUID merchantId) {
        Session newSession = Session.builder()
                .user(user)
                .refreshTokenHash(refreshHash)
                .deviceId(deviceId)
                .expiresAt(expiresAt)
                .userAgent(userAgent)
                .merchantId(merchantId)
                .build();
        sessionRepo.save(newSession);
        log.info("Session created: user={} device={} merchant={} expiresAt={}", user.getId(), deviceId, merchantId, expiresAt);
    }

    public Optional<Session> findByRefreshHashAndDeviceId(String refreshTokenHash, String deviceId) {
        return sessionRepo.findByRefreshTokenHashAndDeviceId(refreshTokenHash, deviceId);
    }

    public void revokeSession(Session existSession) {
        existSession.setRevoked(true);
        sessionRepo.save(existSession);
        log.info("Session revoked: session={}", existSession.getId());
    }
}
