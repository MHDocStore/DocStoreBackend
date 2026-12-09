package com.qicard.docstore.modules.users.dto;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

import java.util.Set;
import java.util.UUID;

// ─────────────────────────────────────────────────────────────────────────────
// Request: Admin assigns the FULL set of features for a user (replaces any
// previous assignment).
// ─────────────────────────────────────────────────────────────────────────────

public class PermissionDtos {

    @Schema(description = "Request body to fully replace a user's feature permissions")
    public record AssignPermissionsRequest(

        @Schema(description = "Complete set of feature keys to grant (validated against the " +
                              "SYSTEM_FEATURES config). Any feature not listed will be revoked.")
        Set<String> features,

        UUID permissionGroupId
    ) {
        @AssertTrue(message = ValidationMessageKeys.REQUIRED)
        public boolean isValid() {
            return (features != null && !features.isEmpty()) || permissionGroupId != null;
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Request: grant or revoke a single feature (optional convenience endpoint)
    // ─────────────────────────────────────────────────────────────────────────

    @Schema(description = "Grant or revoke a single feature")
    public record ToggleFeatureRequest(

        @NotNull(message = ValidationMessageKeys.REQUIRED)
        @Schema(description = "The feature to toggle")
        String feature,

        @NotNull(message = ValidationMessageKeys.REQUIRED)
        @Schema(description = "true = grant, false = revoke")
        Boolean grant
    ) {}

    @Schema(description = "Current permission groups")
    public record UserPermissionsGroupRequest(
            String groupName,

            @Schema(description = "Currently granted features")
            Set<String> features
    ) {}

    // ─────────────────────────────────────────────────────────────────────────
    // Response: what the client gets back
    // ─────────────────────────────────────────────────────────────────────────

    @Schema(description = "Current permission snapshot for a user")
    public record UserPermissionsResponse(
        @Schema(description = "User ID")
        UUID userId,

        @Schema(description = "Currently granted features")
        Set<String> features
    ) {}




    @Schema(description = "Current permission group")
    @Builder
    public record UserPermissionsGroupResponse(
            @Schema(description = "ID")
            UUID id,

            String groupName,

            @Schema(description = "Currently granted features")
            Set<String> features
    ) {}
}
