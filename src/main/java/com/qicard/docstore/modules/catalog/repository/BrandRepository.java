package com.qicard.docstore.modules.catalog.repository;

import com.qicard.docstore.modules.catalog.entity.Brand;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface BrandRepository extends JpaRepository<Brand, UUID> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);

    Optional<Brand> findByIdAndDeletedAtIsNull(UUID id);

    Page<Brand> findAllByDeletedAtIsNull(Pageable pageable);

    Page<Brand> findAllByNameContainingIgnoreCaseAndDeletedAtIsNull(String name, Pageable pageable);
}
