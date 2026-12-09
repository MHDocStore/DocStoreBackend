// com/qicard/docstore/common/utils/TranslationCacheManager.java
package com.qicard.docstore.common.utils;

import com.qicard.docstore.common.enums.TranslationPlatform;
import com.qicard.docstore.common.enums.TranslationScope;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds precomputed, merged translation maps keyed by "{PLATFORM}_{lang}",
 * e.g. "MOBILE_ar", "MOBILE_en", "WEB_ar", "WEB_en".
 * Each map already contains COMMON entries merged with the platform-specific ones.
 */
@Slf4j
@Component
public class TranslationCacheManager {

    private final ConcurrentHashMap<String, Map<String, String>> store = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Map<String, String>> common = new ConcurrentHashMap<>();

    public synchronized void reload(Map<String, Map<String, String>> freshData) {
        store.clear();
        store.putAll(freshData);
        log.info("Translation cache reloaded — {} buckets , {} common", store.size(), common.size());
    }
    public synchronized void reloadCommon(Map<String, Map<String, String>> freshData) {
        common.clear();
        common.putAll(freshData);
        log.info("Translation cache reloaded — {} buckets , {} common", store.size(), common.size());
    }
    public Map<String, String> get(TranslationPlatform platform, String lang) {
        String bucketKey = platform.name() + "_" + lang.toLowerCase();
        return store.getOrDefault(bucketKey, Collections.emptyMap());
    }

    public String getCommonTranslationValue(String key, String lang) {
        return common.getOrDefault(lang, Collections.emptyMap()).get(key);
    }

    public String getTranslationValue(String key, TranslationPlatform platform, String lang) {
        return get(platform, lang).get(key);
    }
}