package com.qicard.docstore.modules.users.repository;

import com.qicard.docstore.modules.users.entity.PermissionGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PermissionGroupRepository extends JpaRepository<PermissionGroup, UUID> {

    Optional<PermissionGroup> findByGroupName(String groupName);

    List<PermissionGroup> findByGroupNameContainingIgnoreCase(String groupName);

    boolean existsByGroupName(String groupName);
}