package com.qicard.docstore.modules.users.repository;

import com.qicard.docstore.modules.users.entity.User;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.enums.UserStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByPhone(String phone);

    boolean existsByPhone(String phone);

    Optional<User> findByEmail(String email);


    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, UUID userId);

    boolean existsByPhoneAndIdNot(String phone, UUID userId);

    @Query("SELECT u FROM User u WHERE u.role = :role AND u.status = :status AND u.deletedAt IS NULL")
    List<User> findByRoleAndStatus(@Param("role") UserRole role, @Param("status") UserStatus status);

    @Query("SELECT u FROM User u WHERE u.fcmToken IS NOT NULL AND u.status = 'ACTIVE' AND u.deletedAt IS NULL")
    List<User> findActiveUsersWithFcmToken();

    @Query("SELECT u FROM User u WHERE u.deletedAt IS NULL ORDER BY u.createdAt DESC")
    List<User> findAllActiveOrderByCreatedAtDesc();

    @Query("SELECT u FROM User u WHERE u.role = :role AND u.deletedAt IS NULL ORDER BY u.createdAt DESC")
    List<User> findByRoleOrderByCreatedAtDesc(@Param("role") UserRole role);

    @Query("SELECT u FROM User u WHERE u.role IN :roles AND u.deletedAt IS NULL ORDER BY u.createdAt DESC")
    List<User> findByRoleInOrderByCreatedAtDesc(@Param("roles") List<UserRole> roles);

    @Query("SELECT u FROM User u WHERE u.status = :status AND u.deletedAt IS NULL ORDER BY u.createdAt DESC")
    List<User> findByStatusOrderByCreatedAtDesc(@Param("status") UserStatus status);

    // softDelete() sets both deletedAt AND status=DELETED, so a DELETED lookup
    // must NOT also require deletedAt IS NULL (findByStatusOrderByCreatedAtDesc
    // above would always return empty for that status) — this is the dedicated
    // path for viewing soft-deleted accounts.
    @Query("SELECT u FROM User u WHERE u.deletedAt IS NOT NULL ORDER BY u.deletedAt DESC")
    List<User> findAllDeletedOrderByDeletedAtDesc();
}