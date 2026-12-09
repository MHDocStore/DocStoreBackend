package com.qicard.docstore.modules.advertising.entity;

import com.qicard.docstore.common.base.BaseEntity;
import com.qicard.docstore.modules.advertising.enums.AdvertisementStatus;
import jakarta.persistence.*;
import lombok.*;

/**
 * Represents a banner advertisement displayed to doctors in the mobile app.
 * When a doctor taps the banner, they are redirected to {@code redirectUrl}.
 */
@Entity
@Table(name = "advertisements")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Advertisement extends BaseEntity {

    /** Human-readable title used internally by Admin/Support (not shown to doctors). */
    @Column(name = "title_en", nullable = false, length = 255)
    private String titleEn;

    @Column(name = "title_ar", nullable = false, length = 255)
    private String titleAr;

    /** Firebase Storage URL (or any CDN URL) for the banner image. */
    @Column(name = "image_url", nullable = false, length = 2048)
    private String imageUrl;

    /**
     * type of ad (externalUrl , category, brand, 0r merchant)
     * */
    @Column(name = "type", nullable = false, length = 20)
    private String type;

    @Column(name = "value", nullable = false, columnDefinition = "TEXT")
    private String value;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private AdvertisementStatus status = AdvertisementStatus.ACTIVE;

    /**
     * Lower value = displayed first.
     * Allows Admin to control banner ordering in the app feed.
     */
    @Column(name = "display_order", nullable = false)
    @Builder.Default
    private Integer displayOrder = 0;
}
