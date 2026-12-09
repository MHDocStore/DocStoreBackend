package com.qicard.docstore.modules.notifications.service;

import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.infrastructure.push.PushNotificationService;
import com.qicard.docstore.modules.notifications.dto.request.BroadcastRequest;
import com.qicard.docstore.modules.notifications.dto.response.BroadcastResponse;
import com.qicard.docstore.modules.notifications.entity.AdminBroadcast;
import com.qicard.docstore.modules.notifications.repository.AdminBroadcastRepository;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.enums.UserStatus;
import com.qicard.docstore.modules.users.repository.UserRepository;
import com.qicard.docstore.modules.users.service.UserPermissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Sends a push notification to every doctor at once — the mobile app's user base — and
 * keeps a history of what was sent. Gated behind the "ADMIN_BULK_NOTIFICATIONS" feature
 * (see UserPermissionService.requireFeature), the same fine-grained-action pattern
 * SupportTicketService.assignTicket uses for SUPPORT_ASSIGN_TICKETS.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminBroadcastService {

    private final AdminBroadcastRepository broadcastRepository;
    private final UserRepository userRepository;
    private final UserPermissionService userPermissionService;
    private final PushNotificationService pushNotificationService;

    @Transactional
    public BroadcastResponse sendBroadcast(UUID adminId, BroadcastRequest request) {
        userPermissionService.requireFeature(adminId, "ADMIN_BULK_NOTIFICATIONS");

        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> DocStoreException.notFound("User not found: " + adminId));

        List<User> doctors = userRepository.findByRoleAndStatus(UserRole.DOCTOR, UserStatus.ACTIVE);

        for (User doctor : doctors) {
            pushNotificationService.sendAdminBroadcast(doctor, request.getTitle(), request.getBody());
        }

        AdminBroadcast broadcast = AdminBroadcast.builder()
                .title(request.getTitle())
                .body(request.getBody())
                .sentBy(admin)
                .recipientCount(doctors.size())
                .build();
        broadcast = broadcastRepository.save(broadcast);

        log.info("Admin {} broadcast '{}' to {} doctors", adminId, request.getTitle(), doctors.size());

        return toResponse(broadcast);
    }

    @Transactional(readOnly = true)
    public Page<BroadcastResponse> getHistory(UUID callerId, Pageable pageable) {
        userPermissionService.requireFeature(callerId, "ADMIN_BULK_NOTIFICATIONS");
        return broadcastRepository.findAllByOrderByCreatedAtDesc(pageable).map(this::toResponse);
    }

    private BroadcastResponse toResponse(AdminBroadcast broadcast) {
        User sender = broadcast.getSentBy();
        String senderName = sender.getProfile() != null ? sender.getProfile().getFullName() : sender.getPhone();
        return BroadcastResponse.builder()
                .id(broadcast.getId())
                .title(broadcast.getTitle())
                .body(broadcast.getBody())
                .sentByName(senderName)
                .recipientCount(broadcast.getRecipientCount())
                .createdAt(broadcast.getCreatedAt())
                .build();
    }
}
