package com.qicard.docstore.modules.users.service;

import com.qicard.docstore.common.service.ConfigsService;
import com.qicard.docstore.modules.users.dto.PermissionDtos;
import com.qicard.docstore.modules.users.entity.PermissionGroup;
import com.qicard.docstore.modules.users.repository.PermissionGroupRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PermissionGroupService {

    private final PermissionGroupRepository permissionGroupRepository;
    private final ConfigsService configsService;

    @Transactional
    public PermissionDtos.UserPermissionsGroupResponse createPermissionGroup(PermissionDtos.UserPermissionsGroupRequest request) {
        log.info("Creating permission group: {}", request.groupName());

        // Check if group name already exists
        if (permissionGroupRepository.existsByGroupName(request.groupName())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Permission group with name '" + request.groupName() + "' already exists"
            );
        }
        requireKnownFeatures(request.features());

        PermissionGroup permissionGroup = new PermissionGroup();
        permissionGroup.setGroupName(request.groupName());
        permissionGroup.setFeatures(request.features());

        PermissionGroup saved = permissionGroupRepository.save(permissionGroup);
        log.info("Permission group created with ID: {}", saved.getId());

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public PermissionDtos.UserPermissionsGroupResponse getPermissionGroup(UUID id) {
        log.info("Fetching permission group with ID: {}", id);

        PermissionGroup permissionGroup = permissionGroupRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Permission group not found with ID: " + id
                ));

        return mapToResponse(permissionGroup);
    }

    @Transactional(readOnly = true)
    public List<PermissionDtos.UserPermissionsGroupResponse> getAllPermissionGroups() {
        log.info("Fetching all permission groups");

        return permissionGroupRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<PermissionDtos.UserPermissionsGroupResponse> searchPermissionGroups(String groupName) {
        log.info("Searching permission groups with name containing: {}", groupName);

        return permissionGroupRepository.findByGroupNameContainingIgnoreCase(groupName).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public PermissionDtos.UserPermissionsGroupResponse updatePermissionGroup(UUID id, PermissionDtos.UserPermissionsGroupRequest request) {
        log.info("Updating permission group with ID: {}", id);

        PermissionGroup permissionGroup = permissionGroupRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Permission group not found with ID: " + id
                ));

        // Check if new group name conflicts with existing (excluding current)
        if (!permissionGroup.getGroupName().equals(request.groupName()) &&
                permissionGroupRepository.existsByGroupName(request.groupName())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Permission group with name '" + request.groupName() + "' already exists"
            );
        }

        permissionGroup.setGroupName(request.groupName());

        // Update features if provided
        if (request.features() != null && !request.features().isEmpty()) {
            requireKnownFeatures(request.features());
            permissionGroup.setFeatures(request.features());
        }

        PermissionGroup updated = permissionGroupRepository.save(permissionGroup);
        log.info("Permission group updated with ID: {}", updated.getId());

        return mapToResponse(updated);
    }

    @Transactional
    public void deletePermissionGroup(UUID id) {
        log.info("Deleting permission group with ID: {}", id);

        if (!permissionGroupRepository.existsById(id)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Permission group not found with ID: " + id
            );
        }

        permissionGroupRepository.deleteById(id);
        log.info("Permission group deleted with ID: {}", id);
    }

    @Transactional
    public PermissionDtos.UserPermissionsGroupResponse addFeaturesToGroup(UUID id, Set<String> features) {
        log.info("Adding features to permission group with ID: {}", id);
        requireKnownFeatures(features);

        PermissionGroup permissionGroup = permissionGroupRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Permission group not found with ID: " + id
                ));

        Set<String> currentFeatures = permissionGroup.getFeatures();
        currentFeatures.addAll(features);
        permissionGroup.setFeatures(currentFeatures);

        PermissionGroup updated = permissionGroupRepository.save(permissionGroup);
        log.info("Features added to permission group with ID: {}", updated.getId());

        return mapToResponse(updated);
    }

    @Transactional
    public PermissionDtos.UserPermissionsGroupResponse removeFeaturesFromGroup(UUID id, Set<String> features) {
        log.info("Removing features from permission group with ID: {}", id);

        PermissionGroup permissionGroup = permissionGroupRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Permission group not found with ID: " + id
                ));

        Set<String> currentFeatures = permissionGroup.getFeatures();
        currentFeatures.removeAll(features);
        permissionGroup.setFeatures(currentFeatures);

        PermissionGroup updated = permissionGroupRepository.save(permissionGroup);
        log.info("Features removed from permission group with ID: {}", updated.getId());

        return mapToResponse(updated);
    }

    /**
     * Rejects any feature string not present in the DB-backed SYSTEM_FEATURES
     * catalog — the runtime replacement for the old enum's compile-time safety.
     */
    private void requireKnownFeatures(Set<String> requestedFeatures) {
        if (requestedFeatures == null || requestedFeatures.isEmpty()) {
            return;
        }
        Set<String> validFeatures = configsService.getSystemFeatures();
        for (String feature : requestedFeatures) {
            if (!validFeatures.contains(feature)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Unknown feature: " + feature
                );
            }
        }
    }

    private PermissionDtos.UserPermissionsGroupResponse mapToResponse(PermissionGroup permissionGroup) {
        return PermissionDtos.UserPermissionsGroupResponse.builder()
                .id(permissionGroup.getId())
                .groupName(permissionGroup.getGroupName())
                .features(permissionGroup.getFeatures())
                .build();
    }
}