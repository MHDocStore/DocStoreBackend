package com.qicard.docstore.modules.users.entity;

import com.qicard.docstore.common.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "user_profiles")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
@AllArgsConstructor
public class UserProfile extends BaseEntity {

    // Shares the same PK as User — no extra FK column in the table.
    // @MapsId makes user_profiles.id == users.id (UUID reused).
    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "full_name", nullable = false, length = 255)
    private String fullName;

    // Medical speciality — drives feed personalization for doctors
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "speciality_id")
    private Speciality speciality;

    // Clinic or hospital nameEn — relevant for DOCTOR/PHARMACIST
    @Column(name = "clinic_name", length = 255)
    private String clinicName;

    // Iraqi governorate (Baghdad, Basra, Mosul, etc.)
    @Column(name = "governorate", length = 128)
    private String governorate;

    // Trade/practice license number — optional for doctors, stored for KYC reference
    @Column(name = "license_number", length = 128)
    private String licenseNumber;

    // Firebase Storage CDN URL
    @Column(name = "avatar_url", length = 512)
    private String avatarUrl;

    // QiCard number or MasterCard account number — optional, set by the user themselves.
    // Required to check installment eligibility with AQSATI (used as the `Identity`
    // field when calling GetCustomerInformation).
    @Column(name = "qi_card_id", length = 64)
    private String qiCardId;
}