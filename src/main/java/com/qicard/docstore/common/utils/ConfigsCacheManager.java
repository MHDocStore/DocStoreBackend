package com.qicard.docstore.common.utils;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * In-memory store for all configs loaded from the CONFIGS table.
 *
 * Lifecycle:
 *  1. On application startup → ConfigsService calls reload() once.
 *  2. On POST /api/v1/configs/refresh → ConfigsService calls reload() again.
 *  3. Any service that needs a config value calls get(key) — zero DB hits.
 *
 * Thread-safety: ConcurrentHashMap handles concurrent reads safely.
 * Writes (reload) are synchronised so two parallel refresh calls
 * don't leave the map in a half-updated state.
 */
@Slf4j
@Component
public class ConfigsCacheManager {

    private final ConcurrentHashMap<String, String> store = new ConcurrentHashMap<>();

    /**
     * Replaces the entire cache with a fresh map.
     * Synchronized so concurrent refresh requests are serialised.
     *
     * @param freshData key→value map freshly loaded from the DB
     */
    public synchronized void reload(Map<String, String> freshData) {
        store.clear();
        store.putAll(freshData);
        log.info("Config cache reloaded — {} entries", store.size());
    }

    /**
     * Returns the value for a key, or null if not present.
     */
    public String get(String key) {
        return store.get(key);
    }

    /**
     * Returns the value for a key, or the provided default if the key is missing.
     */
    public String getOrDefault(String key, String defaultValue) {
        return store.getOrDefault(key, defaultValue);
    }

    /**
     * Returns true if the key exists in the cache.
     */
    public boolean contains(String key) {
        return store.containsKey(key);
    }

    /**
     * Returns an unmodifiable snapshot of all cached configs.
     * Safe to serialise directly into the API response.
     */
    public Map<String, String> getAll() {
        return Collections.unmodifiableMap(store);
    }

    /**
     * Current number of entries in the cache.
     */
    public int size() {
        return store.size();
    }

    /**
     * Splits a comma-separated config value into a set of trimmed, non-blank entries.
     * Returns an empty set if the key is missing or blank.
     * Used for configs that hold a list rather than a single scalar value (e.g. SYSTEM_FEATURES).
     */
    public Set<String> getAsSet(String key) {
        String raw = store.get(key);
        if (raw == null || raw.isBlank()) {
            return Collections.emptySet();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }
}