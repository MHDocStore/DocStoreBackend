// Controller/UserController.java
package com.qicard.docstore.modules.users.controller;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.users.dto.request.UserRequestDTO;
import com.qicard.docstore.modules.users.dto.request.UserUpdateDTO;
import com.qicard.docstore.modules.users.dto.response.UserResponse;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.enums.UserStatus;
import com.qicard.docstore.modules.users.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Tag(name = "User Management", description = "Endpoints for managing users and their profiles")
public class UserController {

    private final UserService userService;
    private final com.qicard.docstore.modules.users.service.UserPermissionService userPermissionService;

    @PostMapping("/create")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Create a new user", description = "Creates a new user with profile (NOT MERCHANT)")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "User created successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid input"),
            @ApiResponse(responseCode = "409", description = "User already exists")
    })
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody UserRequestDTO request,
                                                   @RequestHeader(value = "lang", defaultValue = "en") String lang) {
        UserResponse response = userService.createUser(request, lang);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT') or #id == authentication.principal.userId()")
    @Operation(summary = "Get user by ID", description = "Retrieves a user by their UUID")
    public ResponseEntity<UserResponse> getUserById(@PathVariable UUID id) {
        UserResponse user = userService.getUserById(id);
        return ResponseEntity.ok(user);
    }

    @GetMapping("/phone/{phone}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Get user by phone number", description = "Retrieves a user by their phone number")
    public ResponseEntity<UserResponse> getUserByPhone(@PathVariable String phone) {
        UserResponse user = userService.getUserByPhone(phone);
        return ResponseEntity.ok(user);
    }

    @GetMapping("/email/{email}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Get user by email", description = "Retrieves a user by their email address")
    public ResponseEntity<UserResponse> getUserByEmail(@PathVariable String email) {
        UserResponse user = userService.getUserByEmail(email);
        return ResponseEntity.ok(user);
    }

    @GetMapping
    @Operation(
        summary = "Get all users",
        description = "ADMIN sees every user. A caller who only holds VIEW_MERCHANTS " +
                      "(e.g. a Sales rep) gets merchant accounts only — never staff records."
    )
    @PreAuthorize("hasAnyRole('ADMIN', 'SALES_REP', 'FINANCE', 'SUPPORT')")
    public ResponseEntity<List<UserResponse>> getAllUsers(@AuthenticationPrincipal DocStorePrincipal principal) {
        if (principal.role() == UserRole.ADMIN) {
            return ResponseEntity.ok(userService.getAllUsers());
        }
        var ownFeatures = userPermissionService.getFeaturesForUser(principal.userId());
        if (ownFeatures.contains("VIEW_ALL_USERS")) {
            return ResponseEntity.ok(userService.getAllUsers());
        }
        if (ownFeatures.contains("VIEW_MERCHANTS")) {
            return ResponseEntity.ok(userService.getUsersByRole(UserRole.MERCHANT));
        }
        throw new com.qicard.docstore.common.exceptions.DocStoreException(
            HttpStatus.FORBIDDEN,
            com.qicard.docstore.common.constants.ApiErrorCodes.PERMISSION_DENIED,
            "You do not have access to the user list"
        );
    }

    @GetMapping("/role/{role}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Get users by role", description = "Retrieves users filtered by role")
    public ResponseEntity<List<UserResponse>> getUsersByRole(@PathVariable UserRole role) {
        List<UserResponse> users = userService.getUsersByRole(role);
        return ResponseEntity.ok(users);
    }

    @GetMapping("/status/{status}")
    @Operation(summary = "Get users by status", description = "Retrieves users filtered by status")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    public ResponseEntity<List<UserResponse>> getUsersByStatus(@PathVariable UserStatus status) {
        List<UserResponse> users = userService.getUsersByStatus(status);
        return ResponseEntity.ok(users);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT') or #id == authentication.principal.userId()")
    @Operation(summary = "Update user", description = "Updates an existing user")
    public ResponseEntity<UserResponse> updateUser(
            @PathVariable UUID id,
            @Valid @RequestBody UserUpdateDTO updateDTO,
            @AuthenticationPrincipal DocStorePrincipal principal,
            @RequestHeader(value = "lang", defaultValue = "en") String lang
            ) {
        // Role changes are an administrator-only operation. In particular, a
        // support user must not be able to promote themselves through this route.
        if (updateDTO.getRole() != null && principal.role() != UserRole.ADMIN) {
            throw new com.qicard.docstore.common.exceptions.DocStoreException(
                    HttpStatus.FORBIDDEN,
                    com.qicard.docstore.common.constants.ApiErrorCodes.PERMISSION_DENIED,
                    "Only administrators can change user roles"
            );
        }
        // Self-service edits must never change authorization or account state,
        // even for an administrator editing their own profile.
        if (id.equals(principal.userId()) && (updateDTO.getRole() != null
                || updateDTO.getStatus() != null
                || updateDTO.getPasswordChangeRequired() != null)) {
            throw new com.qicard.docstore.common.exceptions.DocStoreException(
                    HttpStatus.FORBIDDEN,
                    com.qicard.docstore.common.constants.ApiErrorCodes.PERMISSION_DENIED,
                    "Privileged account fields cannot be changed through self-service"
            );
        }
        UserResponse updatedUser = userService.updateUser(id, updateDTO, lang);
        return ResponseEntity.ok(updatedUser);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Soft delete user", description = "Soft deletes a user by setting deleted_at timestamp")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    public void deleteUser(
            @Parameter(description = "User UUID") @PathVariable UUID id) {
        userService.deleteUser(id);
    }

    @DeleteMapping("/{id}/hard")
    @Operation(summary = "Hard delete user", description = "Permanently deletes a user from database (admin only)")
    @PreAuthorize("hasRole('ADMIN')")
    public void hardDeleteUser(@PathVariable UUID id) {
        userService.hardDeleteUser(id);
    }

    @PatchMapping("/{id}/activate")
    @Operation(summary = "Activate user", description = "Activates a user account")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    public ResponseEntity<UserResponse> activateUser(@PathVariable UUID id) {
        UserResponse user = userService.activateUser(id);
        return ResponseEntity.ok(user);
    }

    @PatchMapping("/{id}/deactivate")
    @Operation(summary = "Deactivate user", description = "Deactivates a user account")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    public ResponseEntity<UserResponse> deactivateUser(@PathVariable UUID id) {
        UserResponse user = userService.deactivateUser(id);
        return ResponseEntity.ok(user);
    }

    @PatchMapping("/{id}/accept-terms")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT') or #id == authentication.principal.userId()")
    @Operation(summary = "Accept terms and conditions", description = "Records user's acceptance of T&C")
    public ResponseEntity<UserResponse> acceptTerms(@PathVariable UUID id) {
        UserResponse user = userService.acceptTerms(id);
        return ResponseEntity.ok(user);
    }

    @PostMapping("/{id}/regenerate-temp-password")
    @Operation(summary = "Regenerate temporary password",
            description = "Generates a new temporary password for a user, hashes and stores it, " +
                    "and returns the raw value once so it can be shared with the user (admin only)")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    public ResponseEntity<UserResponse> regenerateTemporaryPassword(@PathVariable UUID id) {
        UserResponse user = userService.regenerateTemporaryPassword(id);
        return ResponseEntity.ok(user);
    }

    @PatchMapping("/{id}/fcm-token")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT') or #id == authentication.principal.userId()")
    @Operation(summary = "Update FCM token", description = "Updates user's Firebase Cloud Messaging token")
    public ResponseEntity<Void> updateFcmToken(
            @PathVariable UUID id,
            @RequestBody String fcmToken) {
        userService.updateFcmToken(id, fcmToken);
        return ResponseEntity.ok().build();
    }

    @PatchMapping("/{id}/language")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT') or #id == authentication.principal.userId()")
    @Operation(summary = "Update preferred language", description = "Updates user's preferred language (\"ar\"/\"en\"), called the moment the app's language toggle changes — used to localize push notifications")
    public ResponseEntity<Void> updatePreferredLanguage(
            @PathVariable UUID id,
            @RequestBody String language) {
        userService.updatePreferredLanguage(id, language);
        return ResponseEntity.ok().build();
    }
}
