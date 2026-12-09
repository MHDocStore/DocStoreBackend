package com.qicard.docstore.modules.notifications.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.modules.users.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;

@Entity
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class Notification extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    // Both languages are stored so the notification center can render a user's history in
    // whichever language they're using right now, not whichever was active when it arrived
    // (see NotificationService — the `lang` header picks one of these two at read time,
    // same as everywhere else localized content is served in this app).
    @Column(name = "title_ar", nullable = false)
    private String titleAr;

    @Column(name = "title_en", nullable = false)
    private String titleEn;

    @Column(name = "body_ar", nullable = false, columnDefinition = "TEXT")
    private String bodyAr;

    @Column(name = "body_en", nullable = false, columnDefinition = "TEXT")
    private String bodyEn;

    /**
     * Notification category/event type (e.g. 'ORDER_SHIPPED', 'TICKET_REPLIED') — same
     * values used in the FCM push payload's "type" field.
     */
    @Column(name = "type", nullable = false)
    private String type;

    /** Null until the user opens/reads the notification. */
    @Column(name = "read_at")
    private OffsetDateTime readAt;

    /**
     * Deep-link payload, e.g. {"orderCode": "K3F9Q"} or {"ticketId": "..."} — mirrors the
     * data fields sent alongside the FCM push for the same event.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "data", columnDefinition = "jsonb")
    private Map<String, Object> data;

    public boolean isRead() {
        return readAt != null;
    }
}
