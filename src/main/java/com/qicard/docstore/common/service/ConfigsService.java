package com.qicard.docstore.common.service;

import com.qicard.docstore.common.repository.ConfigRepository;
import com.qicard.docstore.common.utils.ConfigsCacheManager;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigsService {

    /**
     * Key of the configs row holding the comma-separated list of grantable
     * system feature names — the DB-backed replacement for the old
     * SystemFeature enum. See seed_system_feature_configs.sql.
     */
    public static final String SYSTEM_FEATURES_KEY = "SYSTEM_FEATURES";

    private final ConfigRepository configRepository;
    private final ConfigsCacheManager configsCacheManager;

    /**
     * Called automatically by Spring once the bean is fully initialised
     * (i.e. after the DB connection is ready).
     *
     * This is the startup load — every active config row is pulled from the DB
     * and placed into the in-memory CacheManager.
     */
    @PostConstruct
    public void loadOnStartup() {
        log.info("Loading configs from DB on application startup...");
        refresh();
    }

    /**
     * Reloads all active configs from the DB into the in-memory cache.
     * Called on startup and on demand via POST /api/v1/configs/refresh.
     */
    public void refresh() {
        Map<String, String> freshData = configRepository.findAllByActiveTrue()
                .stream()
                .collect(Collectors.toMap(
                        config -> config.getKey(),
                        config -> config.getValue()
                ));

        configsCacheManager.reload(freshData);
        log.info("Config cache refreshed — {} active entries loaded", freshData.size());
    }

    /**
     * Returns all configs as a key→value map, reloading from the DB first.
     * This is what the frontend receives on GET /api/v1/configs — called once
     * per app launch, so the extra DB hit is negligible, and it means a config
     * edited directly in the table (e.g. CURRENT_APP_VERSION) takes effect on
     * the very next app launch without anyone remembering to call
     * POST /api/v1/configs/refresh first.
     */
    public Map<String, String> getAll() {
        refresh();
        return configsCacheManager.getAll();
    }

    /**
     * Returns the value for a specific key, or null if not present.
     * Use this inside other services: configsService.get("DELIVERY_TAX_RATE")
     */
    public String get(String key) {
        return configsCacheManager.get(key);
    }

    /**
     * Returns the value for a specific key, or the given default if missing.
     */
    public String getOrDefault(String key, String defaultValue) {
        return configsCacheManager.getOrDefault(key, defaultValue);
    }

    /**
     * Returns the value for a key parsed as a BigDecimal, or the given default if missing/blank.
     * Use for rates and amounts (e.g. commission percentages) — never parse money as double.
     */
    public java.math.BigDecimal getBigDecimal(String key, java.math.BigDecimal defaultValue) {
        String raw = get(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return new java.math.BigDecimal(raw.trim());
    }

    /**
     * Returns the value for a key parsed as an int, or the given default if missing/blank.
     */
    public int getInt(String key, int defaultValue) {
        String raw = get(key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(raw.trim());
    }

    /**
     * Returns the canonical set of grantable system feature names, backed by the
     * SYSTEM_FEATURES config row. Use this to validate feature strings before
     * persisting a UserPermission or PermissionGroup. Reads the in-memory cache
     * only (no DB hit) — this is called on every permission grant/create, unlike
     * getAll()/getSystemFeaturesFresh() which are once-per-launch calls.
     */
    public Set<String> getSystemFeatures() {
        return configsCacheManager.getAsSet(SYSTEM_FEATURES_KEY);
    }

    /**
     * Same as getSystemFeatures(), but reloads the cache from the DB first —
     * what GET /api/v1/configs/system-features returns, so a feature added
     * directly in the table takes effect on the client's very next fetch.
     */
    public Set<String> getSystemFeaturesFresh() {
        refresh();
        return getSystemFeatures();
    }
}