package com.qicard.docstore.infrastructure.push;

import com.qicard.docstore.modules.orders.entity.Order;
import com.qicard.docstore.modules.support.entity.SupportTicket;
import com.qicard.docstore.modules.users.entity.User;

/**
 * Sends FCM push notifications to a user's mobile device.
 *
 * Kept as an interface (mirroring {@link com.qicard.docstore.infrastructure.sms.SmsService})
 * so order/ticket flows depend on this contract rather than the Firebase SDK directly.
 */
public interface PushNotificationService {

    /**
     * Order confirmation — currently NOT called anywhere (disabled per product decision;
     * only the shipped notification fires). Kept in case it's wanted again later.
     */
    void sendOrderCreated(User recipient, Order order);

    /** Order shipped — sent to the doctor once the order moves from NEW to PROCESSING. */
    void sendOrderShipped(User recipient, Order order);

    /** Support ticket replied — sent to the doctor when staff posts the reply that closes their ticket. */
    void sendTicketReplied(User recipient, SupportTicket ticket);

    /**
     * Admin broadcast — same title/body for every recipient regardless of language (an admin
     * types this once, unlike the other notification types which have separate ar/en copy).
     * Carries no deep-link data — tapping it just opens the app, no click action.
     */
    void sendAdminBroadcast(User recipient, String title, String body);
}
