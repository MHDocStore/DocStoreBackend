package com.qicard.docstore.modules.catalog.repository;

import com.qicard.docstore.modules.catalog.entity.ProductInstallmentConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ProductInstallmentConfigRepository extends JpaRepository<ProductInstallmentConfig, UUID> {

    Optional<ProductInstallmentConfig> findByProductId(UUID productId);
}