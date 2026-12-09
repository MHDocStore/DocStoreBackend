package com.qicard.docstore.modules.users.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.Objects;
import java.util.UUID;

/**
 * Stores the set of system feature keys granted to a specific user. Valid feature
 * strings are the canonical SYSTEM_FEATURES list in the configs table (see
 * ConfigsService.getSystemFeatures()).
 *
 * One row per (user_id, feature) pair.  There is no BaseEntity here because
 * these rows have no lifecycle (no soft-delete, no updated_at) — they are
 * simply present or absent.
 */
@Entity
@Table(
    name = "user_permissions",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "feature"})
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserPermission {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "feature", nullable = false, length = 60)
    private String feature;

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof UserPermission that)) return false;
        return Objects.equals(userId, that.userId) && feature == that.feature;
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, feature);
    }
}

