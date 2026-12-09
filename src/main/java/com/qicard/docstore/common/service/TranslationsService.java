// com/qicard/docstore/common/service/TranslationsService.java
package com.qicard.docstore.common.service;

import com.qicard.docstore.common.entity.TranslationModel;
import com.qicard.docstore.common.enums.TranslationPlatform;
import com.qicard.docstore.common.enums.TranslationScope;
import com.qicard.docstore.common.exceptions.DocStoreException;
import com.qicard.docstore.common.repository.ConfigRepository;
import com.qicard.docstore.common.repository.TranslationRepository;
import com.qicard.docstore.common.utils.TranslationCacheManager;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class TranslationsService {

    private static final List<String> SUPPORTED_LANGS = List.of("ar", "en");
    private static final String VERSION_CONFIG_KEY = "TRANSLATIONS_VERSION";

    private final TranslationCacheManager cacheManager;
    private final TranslationRepository translationRepository;
    private final ConfigRepository configRepository;
    private final ConfigsService configsService;

    // ---------------------------------------------------------------
    // Public read API
    // ---------------------------------------------------------------

    public Map<String, String> getTranslations(TranslationPlatform platform, String lang) {
        validateLang(lang);
        return cacheManager.get(platform, lang.toLowerCase());
    }

    /**
     * Returns the current TRANSLATIONS_VERSION, reloading the configs cache
     * from the DB first — clients call this at launch and re-fetch
     * getTranslations() only when it differs from their locally cached copy.
     */
    public String getVersion() {
        configsService.refresh();
        return configsService.get(VERSION_CONFIG_KEY);
    }

    // ---------------------------------------------------------------
    // Admin CRUD
    // ---------------------------------------------------------------

    public Page<TranslationModel> list(TranslationScope scope, String category, Pageable pageable) {
        return translationRepository.search(scope, category, pageable);
    }

    @Transactional
    public TranslationModel create(TranslationModel translation) {
        if (translationRepository.existsByTranslationKeyAndScope(translation.getTranslationKey(), translation.getScope())) {
            throw new DocStoreException(HttpStatus.CONFLICT, "TRANSLATION_KEY_EXISTS",
                    "A translation with key '" + translation.getTranslationKey() + "' already exists for scope " + translation.getScope());
        }

        translation = translationRepository.save(translation);
        refresh();

        return translation;
    }

    @Transactional
    public TranslationModel update(UUID id, TranslationModel dto) {
        TranslationModel entity = translationRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND, "TRANSLATION_NOT_FOUND",
                        "Translation not found: " + id));

        boolean keyOrScopeChanged = !entity.getTranslationKey().equals(dto.getTranslationKey())
                || entity.getScope() != dto.getScope();

        if (keyOrScopeChanged && translationRepository.existsByTranslationKeyAndScope(dto.getTranslationKey(), dto.getScope())) {
            throw new DocStoreException(HttpStatus.CONFLICT, "TRANSLATION_KEY_EXISTS",
                    "A translation with key '" + dto.getTranslationKey() + "' already exists for scope " + dto.getScope());
        }

        entity = translationRepository.save(entity);
        refresh();

        return entity;
    }

    @Transactional
    public void delete(UUID id) {
        TranslationModel entity = translationRepository.findById(id)
                .orElseThrow(() -> new DocStoreException(HttpStatus.NOT_FOUND, "TRANSLATION_NOT_FOUND",
                        "Translation not found: " + id));

        translationRepository.delete(entity);
        refresh();
    }

    // ---------------------------------------------------------------
    // Cache reload + version bump
    // ---------------------------------------------------------------

    /** Reloads the cache and bumps TRANSLATIONS_VERSION so clients know to re-fetch. */
    @Transactional
    public void refresh() {
        reloadCache();
        bumpVersion();
    }

    @PostConstruct
    private void reloadCache() {
        List<TranslationModel> all = translationRepository.findAllByActiveTrue();
        Map<String, Map<String, String>> buckets = new HashMap<>();
        Map<String, Map<String, String>> commonBuckets = new HashMap<>();
        for (String lang : SUPPORTED_LANGS) {
            Map<String, String> common = extract(all, TranslationScope.COMMON, lang);
            commonBuckets.put(lang, common);
            for (TranslationPlatform platform : TranslationPlatform.values()) {
                TranslationScope platformScope = TranslationScope.valueOf(platform.name());

                Map<String, String> merged = new HashMap<>(common);
                merged.putAll(extract(all, platformScope, lang)); // platform-specific overrides common on key clash

                buckets.put(platform.name() + "_" + lang, merged);
            }

        }
        cacheManager.reload(buckets);
        cacheManager.reloadCommon(commonBuckets);
    }

    private Map<String, String> extract(List<TranslationModel> all, TranslationScope scope, String lang) {
        return all.stream()
                .filter(t -> t.getScope() == scope)
                .filter(t -> valueFor(t, lang) != null)
                .collect(Collectors.toMap(TranslationModel::getTranslationKey, t -> valueFor(t, lang)));
    }

    private String valueFor(TranslationModel t, String lang) {
        return "ar".equals(lang) ? t.getValueAr() : t.getValueEn();
    }

    private void bumpVersion() {
        configRepository.findByKeyAndActiveTrue(VERSION_CONFIG_KEY).ifPresentOrElse(cfg -> {
            int current = parseIntSafe(cfg.getValue());
            cfg.setValue(String.valueOf(current + 1));
            configRepository.save(cfg);
        }, () -> log.warn("Config key '{}' not found — seed it via the migration script", VERSION_CONFIG_KEY));

        // Keep the /configs in-memory cache in sync so clients see the new version immediately
        configsService.refresh();
    }

    private int parseIntSafe(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void validateLang(String lang) {
        if (lang == null || !SUPPORTED_LANGS.contains(lang.toLowerCase())) {
            throw new DocStoreException(HttpStatus.BAD_REQUEST, "INVALID_LANGUAGE",
                    "lang must be one of: " + SUPPORTED_LANGS);
        }
    }
}