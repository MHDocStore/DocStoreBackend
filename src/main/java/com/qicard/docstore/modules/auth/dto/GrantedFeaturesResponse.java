package com.qicard.docstore.modules.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Set;

/**
 * INTEGRATION GUIDE
 * ─────────────────
 * Add `grantedFeatures` to whatever DTO you currently return from:
 *
 *   POST /api/v1/auth/staff/verify-otp   (staff login final step)
 *   POST /api/v1/auth/doctor/login/confirm
 *   GET  /api/v1/users/me                (current user profile)
 *
 * In those service methods, inject UserPermissionService and call:
 *
 *   Set<String> features = permissionService.getFeaturesForUser(user.getId());
 *
 * Then include it in the response DTO shown below.
 *
 * The Flutter client reads this list once on login and stores it in
 * SharedPreferences / session state — no extra API call needed.
 */

@Schema(description = "Minimal addition to any auth/me response — the features this user can access")
public record GrantedFeaturesResponse(

    @Schema(description = "Set of feature keys the user is allowed to see, validated against the " +
                          "SYSTEM_FEATURES config. The Flutter sidebar renders only tabs present in this set.")
    Set<String> grantedFeatures
) {}

/*
 * Example: in your existing StaffLoginResponse (or wherever you build the JWT response),
 * add one field:
 *
 *   public record StaffLoginResponse(
 *       String accessToken,
 *       String refreshToken,
 *       String role,
 *       Set<String> grantedFeatures   // ← add this
 *   ) {}
 *
 * And in the service:
 *
 *   Set<String> features = permissionService.getFeaturesForUser(user.getId());
 *   return new StaffLoginResponse(jwt, refreshToken, user.getRole().name(), features);
 */
