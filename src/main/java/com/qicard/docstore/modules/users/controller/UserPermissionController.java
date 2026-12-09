package com.qicard.docstore.modules.users.controller;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.users.dto.PermissionDtos;
import com.qicard.docstore.modules.users.service.UserPermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/users/{userId}/permissions")
@RequiredArgsConstructor
@Tag(name = "Admin — User Permissions", description = "Assign or revoke dashboard feature access per user")
public class UserPermissionController {

    private final UserPermissionService permissionService;

    // ── GET current permissions ───────────────────────────────────────────────

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SALES_REP', 'FINANCE', 'SUPPORT')")
    @Operation(summary = "Get all features granted to a user")
    public ResponseEntity<PermissionDtos.UserPermissionsResponse> getPermissions(
            @PathVariable UUID userId) {
        return ResponseEntity.ok(permissionService.getPermissions(userId));
    }

    // ── REPLACE full permission set ───────────────────────────────────────────

    @PutMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SALES_REP', 'FINANCE', 'SUPPORT')")
    @Operation(
        summary = "Replace a user's entire feature set",
        description = "Sends the complete list of features the user should have. " +
                      "Any previously granted feature NOT in this list will be revoked. " +
                      "A non-ADMIN caller may only grant features they themselves hold."
    )
    public ResponseEntity<PermissionDtos.UserPermissionsResponse> assignPermissions(
            @PathVariable UUID userId,
            @Valid @RequestBody PermissionDtos.AssignPermissionsRequest request,
            @AuthenticationPrincipal DocStorePrincipal caller) {
        return ResponseEntity.ok(permissionService.assignPermissions(userId, request, caller));
    }

    // ── Toggle a single feature ───────────────────────────────────────────────

    @PatchMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SALES_REP', 'FINANCE', 'SUPPORT')")
    @Operation(
        summary = "Grant or revoke a single feature",
        description = "Use this for quick toggles without having to resend the full feature set. " +
                      "A non-ADMIN caller may only grant a feature they themselves hold."
    )
    public ResponseEntity<PermissionDtos.UserPermissionsResponse> toggleFeature(
            @PathVariable UUID userId,
            @Valid @RequestBody PermissionDtos.ToggleFeatureRequest request,
            @AuthenticationPrincipal DocStorePrincipal caller) {
        return ResponseEntity.ok(permissionService.toggleFeature(userId, request, caller));
    }

}
