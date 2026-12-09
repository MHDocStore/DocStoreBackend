// DTOs/UserResponseDTO.java
package com.qicard.docstore.modules.users.dto.response;

import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.enums.UserStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {
    private UUID id;
    private String phone;
    private String email;
    private UserRole role;
    private UserStatus status;
    private String firstTimePassword;
    private boolean passwordChangeRequired;
    private OffsetDateTime termsAcceptedAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    // Only populated when role == MERCHANT — the linked Merchant record's own
    // UUID (distinct from the User id), needed by the admin UI to call the
    // /merchants/{merchantId}/... endpoints for this user.
    private UUID merchantId;

    // Profile
    private String fullName;
    private String specialityCode;
    private String clinicName;
    private String governorate;
    private String licenseNumber;
    private String avatarUrl;
    private String qiCardId;
}