package com.qicard.docstore.modules.users.repository;

import com.qicard.docstore.modules.users.entity.UserPermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface UserPermissionRepository extends JpaRepository<UserPermission, UUID> {

    List<UserPermission> findByUserId(UUID userId);

    Set<String> findFeatureByUserId(UUID userId); // projection

    @Query("SELECT up.feature FROM UserPermission up WHERE up.userId = :userId")
    Set<String> findFeaturesByUserId(@Param("userId") UUID userId);

    @Modifying
    @Query("DELETE FROM UserPermission up WHERE up.userId = :userId")
    void deleteAllByUserId(@Param("userId") UUID userId);

    boolean existsByUserIdAndFeature(UUID userId, String feature);
}
