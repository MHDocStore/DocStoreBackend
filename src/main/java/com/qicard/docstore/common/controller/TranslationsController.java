// com/qicard/docstore/common/controller/TranslationsController.java
package com.qicard.docstore.common.controller;

import com.qicard.docstore.common.entity.TranslationModel;
import com.qicard.docstore.common.enums.TranslationPlatform;
import com.qicard.docstore.common.enums.TranslationScope;
import com.qicard.docstore.common.service.TranslationsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/translations")
@RequiredArgsConstructor
@Tag(name = "Translations", description = "Server-side UI text translations, served per platform (mobile/web) and language")
public class TranslationsController {

    private final TranslationsService translationsService;

    /**
     * GET /api/v1/translations?platform=mobile&lang=ar
     *
     * Public — called by every client on startup (when its locally cached
     * TRANSLATIONS_VERSION differs from the one returned by /configs).
     * Returns COMMON entries merged with the platform-specific entries
     * for the requested language, as a flat { key: value } map.
     */
    @GetMapping
    @Operation(
            summary = "Get UI translations for a platform + language",
            description = "Returns a flat key/value map merging COMMON translations with " +
                    "MOBILE or WEB scoped translations for the requested language. " +
                    "Served from in-memory cache. No authentication required."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Translations returned successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid 'lang' value")
    })
    public ResponseEntity<Map<String, String>> getTranslations(
            @Parameter(description = "Target client platform", example = "MOBILE")
            @RequestParam TranslationPlatform platform,
            @Parameter(description = "Language code: ar or en", example = "ar")
            @RequestParam String lang) {
        return ResponseEntity.ok(translationsService.getTranslations(platform, lang));
    }

    /**
     * GET /api/v1/translations/version
     *
     * Public — called at client startup to decide whether a re-fetch of
     * getTranslations() is needed (compare against the locally cached
     * version). Reloads the configs cache from the DB on every call.
     */
    @GetMapping("/version")
    @Operation(
            summary = "Get the current translations version",
            description = "Returns TRANSLATIONS_VERSION from the configs table. Reloads the cache " +
                    "from the DB on every call. No authentication required."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Version returned successfully")
    })
    public ResponseEntity<String> getVersion() {
        return ResponseEntity.ok(translationsService.getVersion());
    }

    /**
     * POST /api/v1/translations/refresh
     *
     * Public, no authentication required — same as POST /api/v1/configs/refresh.
     * Reloads the in-memory cache from the DB and bumps TRANSLATIONS_VERSION in
     * configs. Use after editing the translations table directly, or rely on
     * the CRUD endpoints below which call this automatically.
     */
    @PostMapping("/refresh")
    @Operation(
            summary = "Refresh translation cache",
            description = "Reloads all active translations from the database into the in-memory " +
                    "cache and increments TRANSLATIONS_VERSION so clients re-fetch on next launch. " +
                    "No authentication required."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Cache refreshed successfully")
    })
    public ResponseEntity<Void> refresh() {
        translationsService.refresh();
        return ResponseEntity.noContent().build();
    }

    // -----------------------------------------------------------------
    // Admin CRUD
    // -----------------------------------------------------------------

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List translations (Admin only)", description = "Paginated, optionally filtered by scope and category.")
    public ResponseEntity<Page<TranslationModel>> list(
            @RequestParam(required = false) TranslationScope scope,
            @RequestParam(required = false) String category,
            Pageable pageable) {
        return ResponseEntity.ok(translationsService.list(scope, category, pageable));
    }

    @PostMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a translation entry (Admin only)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created"),
            @ApiResponse(responseCode = "409", description = "Key already exists for this scope")
    })
    public ResponseEntity<TranslationModel> create(@Valid @RequestBody TranslationModel dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(translationsService.create(dto));
    }

    @PutMapping("/admin/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a translation entry (Admin only)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Updated"),
            @ApiResponse(responseCode = "404", description = "Not found"),
            @ApiResponse(responseCode = "409", description = "Key already exists for this scope")
    })
    public ResponseEntity<TranslationModel> update(@PathVariable UUID id,
                                                         @Valid @RequestBody TranslationModel dto) {
        return ResponseEntity.ok(translationsService.update(id, dto));
    }

    @DeleteMapping("/admin/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete a translation entry (Admin only)")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        translationsService.delete(id);
        return ResponseEntity.noContent().build();
    }
}