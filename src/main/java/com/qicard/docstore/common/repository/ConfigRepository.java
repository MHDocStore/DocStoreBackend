package com.qicard.docstore.common.repository;

import com.qicard.docstore.common.entity.ConfigModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ConfigRepository extends JpaRepository<ConfigModel, UUID> {

    /**
     * Used by the cache loader — fetches only active configs.
     */
    List<ConfigModel> findAllByActiveTrue();

    /**
     * Convenience lookup by key — used internally by services that need a specific config value.
     */
    Optional<ConfigModel> findByKeyAndActiveTrue(String key);
}