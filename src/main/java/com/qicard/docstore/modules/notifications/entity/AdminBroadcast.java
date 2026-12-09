package com.qicard.docstore.modules.notifications.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.modules.users.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

/**
 * A record of one "send to every doctor" broadcast — separate from {@link Notification},
 * which stores the per-recipient rows (one per doctor) for their in-app history. This is
 * the single row an admin sees in the broadcast history list: what was sent, by whom, and
 * to how many doctors.
 */
@Entity
@Table(name = "admin_broadcasts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class AdminBroadcast extends BaseEntity {

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "body", nullable = false, columnDefinition = "TEXT")
    private String body;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sent_by", nullable = false)
    private User sentBy;

    @Column(name = "recipient_count", nullable = false)
    private int recipientCount;
}
