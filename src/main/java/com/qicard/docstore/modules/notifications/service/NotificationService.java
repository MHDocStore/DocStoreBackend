package com.qicard.docstore.modules.notifications.service;

import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.modules.notifications.dto.response.NotificationResponse;
import com.qicard.docstore.modules.notifications.entity.Notification;
import com.qicard.docstore.modules.notifications.repository.NotificationRepository;
import com.qicard.docstore.modules.users.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Persists the in-app notification center's history — separate from
 * {@link com.qicard.docstore.infrastructure.push.PushNotificationService}, which only
 * fires the (best-effort, fire-and-forget) FCM push. A row is created here regardless of
 * whether the push actually succeeds — e.g. a user with no FCM token registered, or a
 * device offline at send time, should still see it show up next time they open the app.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;

    @Transactional
    public Notification create(User recipient, String type,
                                String titleAr, String titleEn,
                                String bodyAr, String bodyEn,
                                Map<String, Object> data) {
        Notification notification = Notification.builder()
                .user(recipient)
                .type(type)
                .titleAr(titleAr)
                .titleEn(titleEn)
                .bodyAr(bodyAr)
                .bodyEn(bodyEn)
                .data(data)
                .build();
        log.info("Notification created: user={} type={}", recipient.getId(), type);
        return notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> getMyNotifications(UUID userId, String lang, Pageable pageable) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(n -> toResponse(n, lang));
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(UUID userId) {
        return notificationRepository.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public void markRead(UUID userId, UUID notificationId) {
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> DocStoreException.notFound("Notification not found: " + notificationId));
        if (notification.getReadAt() == null) {
            notification.setReadAt(OffsetDateTime.now());
            notificationRepository.save(notification);
        }
    }

    @Transactional
    public void markAllRead(UUID userId) {
        notificationRepository.markAllReadForUser(userId, OffsetDateTime.now());
    }

    private NotificationResponse toResponse(Notification n, String lang) {
        boolean ar = !"en".equalsIgnoreCase(lang);
        return NotificationResponse.builder()
                .id(n.getId())
                .type(n.getType())
                .title(ar ? n.getTitleAr() : n.getTitleEn())
                .body(ar ? n.getBodyAr() : n.getBodyEn())
                .data(n.getData())
                .read(n.isRead())
                .createdAt(n.getCreatedAt())
                .build();
    }
}
