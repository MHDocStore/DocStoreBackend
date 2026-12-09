package com.qicard.docstore.modules.notifications.repository;

import com.qicard.docstore.modules.notifications.entity.AdminBroadcast;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AdminBroadcastRepository extends JpaRepository<AdminBroadcast, UUID> {
    Page<AdminBroadcast> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
