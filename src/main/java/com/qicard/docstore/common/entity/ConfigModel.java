package com.qicard.docstore.common.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "configs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfigModel {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    /**
     * Unique config key — e.g. "APP_VERSION", "MAINTENANCE_MODE", "DELIVERY_TAX_RATE"
     */
    @Column(name = "key", nullable = false, unique = true)
    private String key;

    /**
     * Value stored as plain text — cast to the needed type on the consumer side.
     */
    @Column(name = "value", nullable = false)
    private String value;

    /**
     * Human-readable description of what this config does.
     * Shown in Swagger and useful for the admin who manages the table directly in the DB.
     */
    @Column(name = "description")
    private String description;

    /**
     * If false, this config row is ignored and not returned to the frontend.
     */
    @Column(name = "active", nullable = false)
    private boolean active = true;
}