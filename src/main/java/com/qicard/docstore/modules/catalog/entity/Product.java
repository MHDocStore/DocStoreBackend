package com.qicard.docstore.modules.catalog.entity;

import com.qicard.docstore.common.base.BaseEntity;import com.qicard.docstore.modules.catalog.enums.ProductStatus;
import com.qicard.docstore.modules.users.entity.Merchant;
import com.qicard.docstore.modules.users.entity.Speciality;
import com.qicard.docstore.modules.users.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Array;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "products")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
//@SQLRestriction("deleted_at IS NULL")
public class Product extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "merchant_id", nullable = false)
    private Merchant merchant;

    @Column(name = "name_en", nullable = false)
    private String nameEn;

    @Column(name = "name_ar", nullable = false)
    private String nameAr;

    @Column(name = "description_en", columnDefinition = "TEXT")
    private String descriptionEn;

    @Column(name = "description_ar", columnDefinition = "TEXT")
    private String descriptionAr;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "brand_id", nullable = false)
    private Brand brand;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Speciality category;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private ProductStatus status = ProductStatus.DRAFT;

    /** Admin/support user who last approved or rejected this product. Cleared on re-submission. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;

    @Column(name = "review_note", columnDefinition = "TEXT")
    private String reviewNote;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "country_of_origin")
    private String countryOfOrigin;

    // Low-stock FCM alerts threshold — merchant can configure per-product,
    // but this is the store-wide default
    @Column(name = "product_low_stock_threshold")
    @Builder.Default
    private int productLowStockThreshold = 10;

//    /**
//     * TSVECTOR column managed by a DB trigger — read-only in JPA.
//     * Mapped as String to allow raw reads; never written by the application.
//     */
//    @Column(nameEn = "search_vector", insertable = false, updatable = false)
//    @Type(TextType.class)  // Force text type mapping
//    private String searchVector;

    // ── Relationships ──────────────────────────────────────────

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<ProductUnit> units = new ArrayList<>();


    @Array(length = 50)                          // max 50 images
    @Column(name = "images_urls", columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> imagesUrls = new ArrayList<>();

    @OneToOne(mappedBy = "product", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private ProductInstallmentConfig installmentConfig;
}
