package com.qicard.docstore.modules.users.controller;

import com.qicard.docstore.modules.users.dto.PermissionDtos;
import com.qicard.docstore.modules.users.service.PermissionGroupService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/permission-groups")
@RequiredArgsConstructor
@Slf4j
@PreAuthorize("hasRole('ADMIN')")
public class PermissionGroupController {

    private final PermissionGroupService permissionGroupService;

    @PostMapping
    public ResponseEntity<PermissionDtos.UserPermissionsGroupResponse> createPermissionGroup(
            @Valid @RequestBody PermissionDtos.UserPermissionsGroupRequest request) {
        log.info("POST /api/v1/permission-groups - Creating permission group");
        PermissionDtos.UserPermissionsGroupResponse response = permissionGroupService.createPermissionGroup(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<PermissionDtos.UserPermissionsGroupResponse> getPermissionGroup(@PathVariable UUID id) {
        log.info("GET /api/v1/permission-groups/{} - Fetching permission group", id);
        PermissionDtos.UserPermissionsGroupResponse response = permissionGroupService.getPermissionGroup(id);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    public ResponseEntity<List<PermissionDtos.UserPermissionsGroupResponse>> getAllPermissionGroups() {
        log.info("GET /api/v1/permission-groups - Fetching all permission groups");
        List<PermissionDtos.UserPermissionsGroupResponse> responses = permissionGroupService.getAllPermissionGroups();
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/search")
    public ResponseEntity<List<PermissionDtos.UserPermissionsGroupResponse>> searchPermissionGroups(
            @RequestParam String groupName) {
        log.info("GET /api/v1/permission-groups/search - Searching permission groups with name: {}", groupName);
        List<PermissionDtos.UserPermissionsGroupResponse> responses = permissionGroupService.searchPermissionGroups(groupName);
        return ResponseEntity.ok(responses);
    }

    @PutMapping("/{id}")
    public ResponseEntity<PermissionDtos.UserPermissionsGroupResponse> updatePermissionGroup(
            @PathVariable UUID id,
            @Valid @RequestBody PermissionDtos.UserPermissionsGroupRequest request) {
        log.info("PUT /api/v1/permission-groups/{} - Updating permission group", id);
        PermissionDtos.UserPermissionsGroupResponse response = permissionGroupService.updatePermissionGroup(id, request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletePermissionGroup(@PathVariable UUID id) {
        log.info("DELETE /api/v1/permission-groups/{} - Deleting permission group", id);
        permissionGroupService.deletePermissionGroup(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/add-features")
    public ResponseEntity<PermissionDtos.UserPermissionsGroupResponse> addFeaturesToGroup(
            @PathVariable UUID id,
            @RequestBody Set<String> features) {
        log.info("PATCH /api/v1/permission-groups/{}/add-features - Adding features to permission group", id);
        PermissionDtos.UserPermissionsGroupResponse response = permissionGroupService.addFeaturesToGroup(id, features);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/remove-features")
    public ResponseEntity<PermissionDtos.UserPermissionsGroupResponse> removeFeaturesFromGroup(
            @PathVariable UUID id,
            @RequestBody Set<String> features) {
        log.info("PATCH /api/v1/permission-groups/{}/remove-features - Removing features from permission group", id);
        PermissionDtos.UserPermissionsGroupResponse response = permissionGroupService.removeFeaturesFromGroup(id, features);
        return ResponseEntity.ok(response);
    }
}