package com.qicard.docstore.modules.users.service;

import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.common.service.ConfigsService;
import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.users.dto.PermissionDtos;
import com.qicard.docstore.modules.users.entity.PermissionGroup;
import com.qicard.docstore.modules.users.entity.UserPermission;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.repository.PermissionGroupRepository;
import com.qicard.docstore.modules.users.repository.UserPermissionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserPermissionService {

    private final UserPermissionRepository permissionRepository;
    private final PermissionGroupRepository permissionGroupRepository;
    private final ConfigsService configsService;

    // ── read ──────────────────────────────────────────────────────────────────

    /**
     * Returns the set of features currently granted to a user.
     * This is called by the login/me endpoint to embed permissions in the
     * session response so the Flutter client can build the sidebar immediately.
     */
    @Transactional(readOnly = true)
    public Set<String> getFeaturesForUser(UUID userId) {
        return permissionRepository.findFeaturesByUserId(userId);
    }

    @Transactional(readOnly = true)
    public PermissionDtos.UserPermissionsResponse getPermissions(UUID userId) {
        return new PermissionDtos.UserPermissionsResponse(
            userId,
            permissionRepository.findFeaturesByUserId(userId)
        );
    }

    // ── write ─────────────────────────────────────────────────────────────────

    /**
     * Replaces the user's entire feature set.
     * Used by Admin during account activation or bulk re-assignment.
     */
    @Transactional
    public PermissionDtos.UserPermissionsResponse assignPermissions(
            UUID userId,
            PermissionDtos.AssignPermissionsRequest request,
            DocStorePrincipal caller) {

        Set<String> requested = new HashSet<>();
        if (request.features() != null) {
            requested.addAll(request.features());
        }
        if (request.permissionGroupId() != null) {
            PermissionGroup permissionGroup = permissionGroupRepository.findById(request.permissionGroupId())
                    .orElseThrow(() -> new DocStoreException(
                    HttpStatus.NOT_FOUND,
                    ApiErrorCodes.NOT_FOUND,
                    "Permission group not found"));
            requested.addAll(permissionGroup.getFeatures());
        }
        requireKnownFeatures(requested);
        requireCallerCanGrant(caller, requested);

        // Delete all existing permissions for this user, then insert the new set.
        // Simple and correct — the table is small per user.
        permissionRepository.deleteAllByUserId(userId);

        Set<UserPermission> newPerms = requested.stream()
                .map(f -> UserPermission.builder()
                        .userId(userId)
                        .feature(f)
                        .build())
                .collect(Collectors.toSet());
        permissionRepository.saveAll(newPerms);
        log.info("Permissions replaced: user={} by={} features={}", userId, caller.userId(), requested);


        return new PermissionDtos.UserPermissionsResponse(userId,newPerms.stream().map(UserPermission::getFeature).collect(Collectors.toSet()));
    }

    /**
     * Grant or revoke a single feature without touching the rest.
     */
    @Transactional
    public PermissionDtos.UserPermissionsResponse toggleFeature(
            UUID userId,
            PermissionDtos.ToggleFeatureRequest request,
            DocStorePrincipal caller) {

        if (Boolean.TRUE.equals(request.grant())) {
            requireKnownFeatures(Set.of(request.feature()));
            requireCallerCanGrant(caller, Set.of(request.feature()));
        }

        boolean exists = permissionRepository.existsByUserIdAndFeature(userId, request.feature());

        if (Boolean.TRUE.equals(request.grant())) {
            if (!exists) {
                permissionRepository.save(
                    UserPermission.builder()
                        .userId(userId)
                        .feature(request.feature())
                        .build()
                );
            }
        } else {
            if (exists) {
                // JPA delete by derived query not available for compound where; use JPQL
                permissionRepository.findByUserId(userId).stream()
                    .filter(p -> p.getFeature().equals(request.feature()))
                    .findFirst()
                    .ifPresent(permissionRepository::delete);
            }
        }
        log.info("Permission {}: user={} feature={} by={}",
                Boolean.TRUE.equals(request.grant()) ? "granted" : "revoked", userId, request.feature(), caller.userId());

        return getPermissions(userId);
    }

    // ── delegation ceiling ────────────────────────────────────────────────────

    /**
     * A non-ADMIN caller may grant:
     *  - a MERCHANT_* feature, as long as they hold ADD_MERCHANT_USER or
     *    VIEW_MERCHANTS themselves — this is how a Sales rep onboards a
     *    merchant's tab access without ever holding a merchant feature
     *    personally, so it's a category unlock, not a per-feature ceiling.
     *  - any other feature only if they already hold it themselves (can't
     *    grant more than you have).
     * This is the real security boundary — the Flutter permissions modal
     * filters what it shows for the same reason, but that's UX only.
     */
    private void requireCallerCanGrant(DocStorePrincipal caller, Set<String> requestedFeatures) {
        if (caller == null || caller.role() == UserRole.ADMIN) {
            return;
        }
        Set<String> callerOwnFeatures = getFeaturesForUser(caller.userId());
        boolean canManageMerchantFeatures = callerOwnFeatures.contains("ADD_MERCHANT_USER")
                || callerOwnFeatures.contains("VIEW_MERCHANTS");

        for (String feature : requestedFeatures) {
            boolean isMerchantFeature = feature.startsWith("MERCHANT_");
            if (isMerchantFeature) {
                if (!canManageMerchantFeatures) {
                    throw new DocStoreException(
                        HttpStatus.FORBIDDEN,
                        ApiErrorCodes.PERMISSION_DENIED,
                        "You cannot manage merchant features without ADD_MERCHANT_USER or VIEW_MERCHANTS"
                    );
                }
                continue;
            }
            if (!callerOwnFeatures.contains(feature)) {
                throw new DocStoreException(
                    HttpStatus.FORBIDDEN,
                    ApiErrorCodes.PERMISSION_DENIED,
                    "You cannot grant a feature you do not hold yourself: " + feature
                );
            }
        }
    }

    /**
     * Rejects any feature string not present in the DB-backed SYSTEM_FEATURES
     * catalog — the runtime replacement for the old enum's compile-time safety.
     */
    private void requireKnownFeatures(Set<String> requestedFeatures) {
        Set<String> validFeatures = configsService.getSystemFeatures();
        for (String feature : requestedFeatures) {
            if (!validFeatures.contains(feature)) {
                throw new DocStoreException(
                    HttpStatus.BAD_REQUEST,
                    ApiErrorCodes.INVALID_REQUEST,
                    "Unknown feature: " + feature
                );
            }
        }
    }

    // ── guard helper (used internally by other services / @PreAuthorize) ──────

    @Transactional(readOnly = true)
    public void requireFeature(UUID userId, String feature) {
        if (!permissionRepository.existsByUserIdAndFeature(userId, feature)) {
            log.warn("Permission denied: user={} feature={}", userId, feature);
            throw new DocStoreException(
                HttpStatus.FORBIDDEN,
                ApiErrorCodes.PERMISSION_DENIED,
                "You do not have access to feature: " + feature
            );
        }
    }

    @Transactional(readOnly = true)
    public void requireAnyFeature(UUID userId, String... features) {
        for (String feature : features) {
            if (permissionRepository.existsByUserIdAndFeature(userId, feature)) return;
        }
        throw new DocStoreException(
                HttpStatus.FORBIDDEN,
                ApiErrorCodes.PERMISSION_DENIED,
                "You do not have access to this feature"
        );
    }
}
