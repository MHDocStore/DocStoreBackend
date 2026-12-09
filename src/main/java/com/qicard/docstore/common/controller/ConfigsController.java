package com.qicard.docstore.common.controller;

import com.qicard.docstore.common.service.ConfigsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/configs")
@RequiredArgsConstructor
@Tag(name = "App Configs", description = "Static key-value configuration loaded at startup and served to all frontend clients")
public class ConfigsController {

    private final ConfigsService configsService;

    /**
     * GET /api/v1/configs
     *
     * No authentication required — called by every frontend client
     * (doctor app, merchant dashboard, etc.) right after launch
     * to load app-wide settings before showing any screen.
     *
     * Example response:
     * {
     *   "APP_VERSION":        "1.0.0",
     *   "MAINTENANCE_MODE":   "false",
     *   "DELIVERY_TAX_RATE":  "0.05",
     *   "SUPPORT_PHONE":      "+9647XXXXXXXXX"
     * }
     */
    @GetMapping
    @Operation(
            summary = "Get all app configs",
            description = "Returns all active key-value configs from the CONFIGS table. " +
                    "Reloads the in-memory cache from the DB on every call, so edits made " +
                    "directly in the table are reflected immediately — no separate refresh needed. " +
                    "No authentication required."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Configs returned successfully")
    })
    public ResponseEntity<Map<String, String>> getAll() {
        return ResponseEntity.ok(configsService.getAll());
    }

    /**
     * GET /api/v1/configs/system-features
     *
     * Returns the canonical set of grantable system feature keys — the
     * DB-backed replacement for the old SystemFeature enum. Consumed by the
     * admin app's permission checklist. Reloads the cache from the DB on
     * every call, same as GET /api/v1/configs. No authentication required.
     */
    @GetMapping("/system-features")
    @Operation(
            summary = "Get grantable system feature keys",
            description = "Returns the SYSTEM_FEATURES config row split into a set of feature keys. " +
                    "This is the canonical list validated against on every permission grant/create."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "System features returned successfully")
    })
    public ResponseEntity<Set<String>> getSystemFeatures() {
        return ResponseEntity.ok(configsService.getSystemFeaturesFresh());
    }

    /**
     * POST /api/v1/configs/refresh
     *
     * Public, no authentication required. Reloads the in-memory cache from the DB
     * without restarting the server. Use this after you insert/update/deactivate
     * a row in the CONFIGS table directly.
     */
    @PostMapping("/refresh")
    @Operation(
            summary = "Refresh config cache",
            description = "Reloads all active configs from the database into the in-memory cache. " +
                    "Call this after editing the CONFIGS table directly in the DB. " +
                    "No authentication required."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Cache refreshed successfully")
    })
    public ResponseEntity<Void> refresh() {
        configsService.refresh();
        return ResponseEntity.noContent().build();
    }
}