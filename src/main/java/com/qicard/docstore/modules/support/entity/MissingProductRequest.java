package com.qicard.docstore.modules.support.entity;

import com.qicard.docstore.common.base.BaseEntity;import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.support.enums.MissingProductStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

@Entity
@Table(name = "missing_product_requests")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLRestriction("deleted_at IS NULL")
public class MissingProductRequest extends BaseEntity {

    /** Doctor or pharmacist who submitted the request. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "product_name", nullable = false)
    private String productName;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private MissingProductStatus status = MissingProductStatus.OPEN;
}
