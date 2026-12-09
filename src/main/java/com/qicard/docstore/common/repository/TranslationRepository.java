// com/qicard/docstore/common/repository/TranslationRepository.java
package com.qicard.docstore.common.repository;

import com.qicard.docstore.common.entity.TranslationModel;
import com.qicard.docstore.common.enums.TranslationScope;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TranslationRepository extends JpaRepository<TranslationModel, UUID> {

    List<TranslationModel> findAllByActiveTrue();

    Optional<TranslationModel> findByTranslationKeyAndScope(String translationKey, TranslationScope scope);

    boolean existsByTranslationKeyAndScope(String translationKey, TranslationScope scope);

    @Query("""
        SELECT t FROM TranslationModel t
        WHERE (:scope IS NULL OR t.scope = :scope)
        AND (:category IS NULL OR t.category = :category)
        ORDER BY t.scope, t.translationKey
        """)
    Page<TranslationModel> search(@Param("scope") TranslationScope scope,
                                  @Param("category") String category,
                                  Pageable pageable);
}