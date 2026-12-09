// com/qicard/docstore/common/entity/TranslationModel.java
package com.qicard.docstore.common.entity;

import com.qicard.docstore.common.enums.TranslationScope;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "translations",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_translation_key_scope",
                columnNames = {"translation_key", "scope"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TranslationModel {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, columnDefinition = "UUID DEFAULT gen_random_uuid()")
    private UUID id;

    /** Dot-namespaced key, e.g. "auth.login.submit_button" */
    @Column(name = "translation_key", nullable = false)
    private String translationKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 20)
    private TranslationScope scope;

    /** Optional grouping for the admin UI, e.g. "auth", "orders", "wallet" */
    @Column(name = "category")
    private String category;

    @Column(name = "value_ar", columnDefinition = "TEXT")
    private String valueAr;

    @Column(name = "value_en", columnDefinition = "TEXT")
    private String valueEn;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}