package com.qicard.docstore.modules.users.entity;

import com.qicard.docstore.common.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "merchant_contacts")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
@AllArgsConstructor
public class MerchantContact extends BaseEntity {

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "merchant_id", nullable = false)
    private Merchant merchant;

    // Public customer service phone (different from user.phone which is auth phone)
    @Column(name = "customer_service_phone", length = 32)
    private String customerServicePhone;

    @Column(name = "sales_email", length = 255)
    private String salesEmail;
}