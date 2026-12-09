package com.qicard.docstore.infrastructure.push;

import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.ApnsConfig;
import com.google.firebase.messaging.Aps;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.qicard.docstore.modules.notifications.service.NotificationService;
import com.qicard.docstore.modules.orders.entity.Order;
import com.qicard.docstore.modules.support.entity.SupportTicket;
import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * Firebase Cloud Messaging implementation of {@link PushNotificationService}.
 *
 * <p>Every call here also persists a row via {@link NotificationService} (the in-app
 * notification center's history) — regardless of whether the FCM push itself succeeds,
 * so a user with no token registered / an offline device still sees it next time they
 * open the app.
 *
 * <p>The "type" field in the data payload (plus whatever id it carries — "orderCode" for
 * orders, "ticketId" for tickets) is the deep-link contract with the Flutter app: on tap,
 * it routes straight to the relevant screen.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FirebasePushNotificationService implements PushNotificationService {

    private static final String TYPE_ORDER_CREATED = "ORDER_CREATED";
    private static final String TYPE_ORDER_SHIPPED = "ORDER_SHIPPED";
    private static final String TYPE_TICKET_REPLIED = "TICKET_REPLIED";
    private static final String TYPE_ADMIN_BROADCAST = "ADMIN_BROADCAST";

    private final FirebaseMessagingHolder firebaseMessagingHolder;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Override
    public void sendOrderCreated(User recipient, Order order) {
        // "#code" — matches the "#code" convention used everywhere else in both apps
        // (doc_store_admin's order screens, dashboards, settlements).
        String code = "#" + order.getIdempotencyKey();
        notify(recipient, TYPE_ORDER_CREATED,
                "تم تأكيد طلبك", "Order Confirmed",
                "تم استلام طلبك رقم " + code + " بنجاح.",
                "Your order " + code + " has been placed successfully.",
                Map.of("orderId", order.getId().toString(), "orderCode", order.getIdempotencyKey()));
    }

    @Override
    public void sendOrderShipped(User recipient, Order order) {
        String code = "#" + order.getIdempotencyKey();
        notify(recipient, TYPE_ORDER_SHIPPED,
                "تم شحن طلبك", "Order Shipped",
                "طلبك رقم " + code + " في الطريق إليك.",
                "Your order " + code + " is on its way.",
                Map.of("orderId", order.getId().toString(), "orderCode", order.getIdempotencyKey()));
    }

    @Override
    public void sendTicketReplied(User recipient, SupportTicket ticket) {
        notify(recipient, TYPE_TICKET_REPLIED,
                "لديك رد على استفسارك", "You have a reply",
                "تم الرد على تذكرة الدعم الخاصة بك. اضغط لعرض الرد.",
                "Your support ticket has been replied to. Tap to view it.",
                Map.of("ticketId", ticket.getId().toString()));
    }

    @Override
    public void sendAdminBroadcast(User recipient, String title, String body) {
        // Same text for ar/en — the admin composes one message, not a per-language pair.
        notify(recipient, TYPE_ADMIN_BROADCAST, title, title, body, body, Map.of());
    }

    private boolean isArabic(User recipient) {
        return !"en".equalsIgnoreCase(recipient.getPreferredLanguage());
    }

    /**
     * Persists the notification-center row (both languages), then sends the FCM push in
     * whichever language the recipient currently prefers.
     */
    private void notify(User recipient, String type,
                         String titleAr, String titleEn, String bodyAr, String bodyEn,
                         Map<String, String> data) {
        Map<String, Object> persistedData = new HashMap<>(data);
        notificationService.create(recipient, type, titleAr, titleEn, bodyAr, bodyEn, persistedData);

        boolean ar = isArabic(recipient);
        send(recipient, ar ? titleAr : titleEn, ar ? bodyAr : bodyEn, type, data);
    }

    private void send(User recipient, String title, String body, String type, Map<String, String> data) {
        FirebaseMessaging firebaseMessaging = firebaseMessagingHolder.messagingOrNull();
        if (firebaseMessaging == null) {
            log.warn("[FCM] Firebase not configured — skipping '{}' push for user {}", type, recipient.getId());
            return;
        }

        String token = recipient.getFcmToken();
        if (token == null || token.isBlank()) {
            log.debug("[FCM] User {} has no FCM token registered — skipping '{}' push", recipient.getId(), type);
            return;
        }

        Message.Builder messageBuilder = Message.builder()
                .setToken(token)
                .setNotification(Notification.builder()
                        .setTitle(title)
                        .setBody(body)
                        .build())
                .putData("type", type)
                .putData("click_action", "FLUTTER_NOTIFICATION_CLICK")
                .setAndroidConfig(AndroidConfig.builder()
                        .setNotification(AndroidNotification.builder()
                                .setClickAction("FLUTTER_NOTIFICATION_CLICK")
                                .build())
                        .build())
                .setApnsConfig(ApnsConfig.builder()
                        .setAps(Aps.builder().setSound("default").build())
                        .build());
        data.forEach(messageBuilder::putData);
        Message message = messageBuilder.build();

        try {
            String messageId = firebaseMessaging.send(message);
            log.info("[FCM] Sent '{}' push to user {} — messageId={}", type, recipient.getId(), messageId);
        } catch (FirebaseMessagingException e) {
            if (e.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED
                    || e.getMessagingErrorCode() == MessagingErrorCode.INVALID_ARGUMENT) {
                log.warn("[FCM] Token for user {} is invalid/unregistered — clearing it", recipient.getId());
                recipient.updateFcmToken(null);
                userRepository.save(recipient);
            } else {
                log.error("[FCM] Failed to send '{}' push to user {}: {}", type, recipient.getId(), e.getMessage());
            }
        }
    }
}
