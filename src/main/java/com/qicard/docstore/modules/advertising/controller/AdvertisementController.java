package com.qicard.docstore.modules.advertising.controller;

import com.qicard.docstore.modules.advertising.dto.request.AdvertisementRequestDto;
import com.qicard.docstore.modules.advertising.dto.response.AdvertisementResponseDto;
import com.qicard.docstore.modules.advertising.service.AdvertisementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * REST controller for the Advertisement feature.
 *
 * <p>Two sets of endpoints:
 * <ol>
 *   <li><b>Public (Doctor):</b>  {@code GET /api/v1/advertisements} — returns active banners.</li>
 *   <li><b>Admin:</b>             Full CRUD under {@code /api/v1/admin/advertisements}.</li>
 * </ol>
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Advertisements", description = "Banner advertisements shown to doctors in the app feed")
public class AdvertisementController {

    private final AdvertisementService advertisementService;

    // ──────────────────────────────────────────────────────────────────
    // Doctor-facing endpoint (DOCTOR role)
    // ──────────────────────────────────────────────────────────────────

    @Operation(
        summary = "Get active advertisements",
        description = "Returns all ACTIVE banner advertisements sorted by display order. "
                    + "Called by the doctor app home feed. When a doctor taps a banner, "
                    + "the client should open redirectUrl in the device browser or in-app WebView.",
        security = @SecurityRequirement(name = "bearerAuth")
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "List of active advertisements (may be empty)"),
        @ApiResponse(responseCode = "401", description = "Missing or invalid JWT token")
    })
    @GetMapping("/api/v1/advertisements")
    public ResponseEntity<List<AdvertisementResponseDto>> getActiveAdvertisements() {
        return ResponseEntity.ok(advertisementService.getActiveAdvertisements());
    }

    // ──────────────────────────────────────────────────────────────────
    // Admin management endpoints (ADMIN role only)
    // ──────────────────────────────────────────────────────────────────

    @Operation(
        summary = "List all advertisements (Admin)",
        description = "Returns all non-deleted advertisements (ACTIVE and INACTIVE) for Admin management.",
        security = @SecurityRequirement(name = "bearerAuth")
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Full list of advertisements"),
        @ApiResponse(responseCode = "403", description = "Caller does not have ADMIN role")
    })
    @GetMapping("/api/v1/admin/advertisements")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdvertisementResponseDto>> getAllAdvertisements() {
        return ResponseEntity.ok(advertisementService.getAllAdvertisements());
    }

    @Operation(
        summary = "Get advertisement by ID (Admin)",
        security = @SecurityRequirement(name = "bearerAuth")
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Advertisement found"),
        @ApiResponse(responseCode = "404", description = "Advertisement not found or deleted"),
        @ApiResponse(responseCode = "403", description = "Caller does not have ADMIN role")
    })
    @GetMapping("/api/v1/admin/advertisements/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdvertisementResponseDto> getAdvertisementById(
        @Parameter(description = "UUID of the advertisement", required = true)
        @PathVariable UUID id
    ) {
        return ResponseEntity.ok(advertisementService.getAdvertisementById(id));
    }

    @Operation(
        summary = "Create advertisement (Admin)",
        description = "Creates a new banner advertisement. "
                    + "Set status to INACTIVE to prepare it before making it visible.",
        security = @SecurityRequirement(name = "bearerAuth")
    )
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Advertisement created"),
        @ApiResponse(responseCode = "400", description = "Validation error in request body"),
        @ApiResponse(responseCode = "403", description = "Caller does not have ADMIN role")
    })
    @PostMapping("/api/v1/admin/advertisements")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdvertisementResponseDto> createAdvertisement(
        @Valid @RequestBody AdvertisementRequestDto requestDto
    ) {
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(advertisementService.createAdvertisement(requestDto));
    }

    @Operation(
        summary = "Update advertisement (Admin)",
        description = "Updates an existing advertisement. "
                    + "Only fields provided in the request body are changed. "
                    + "Use this to toggle status between ACTIVE and INACTIVE.",
        security = @SecurityRequirement(name = "bearerAuth")
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Advertisement updated"),
        @ApiResponse(responseCode = "400", description = "Validation error in request body"),
        @ApiResponse(responseCode = "404", description = "Advertisement not found or deleted"),
        @ApiResponse(responseCode = "403", description = "Caller does not have ADMIN role")
    })
    @PutMapping("/api/v1/admin/advertisements/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdvertisementResponseDto> updateAdvertisement(
        @Parameter(description = "UUID of the advertisement", required = true)
        @PathVariable UUID id,
        @Valid @RequestBody AdvertisementRequestDto requestDto
    ) {
        return ResponseEntity.ok(advertisementService.updateAdvertisement(id, requestDto));
    }

    @Operation(
        summary = "Delete advertisement (Admin)",
        description = "Soft-deletes an advertisement. The record is retained in the database "
                    + "for audit purposes but is no longer returned to doctors.",
        security = @SecurityRequirement(name = "bearerAuth")
    )
    @ApiResponses({
        @ApiResponse(responseCode = "204", description = "Advertisement deleted"),
        @ApiResponse(responseCode = "404", description = "Advertisement not found or already deleted"),
        @ApiResponse(responseCode = "403", description = "Caller does not have ADMIN role")
    })
    @DeleteMapping("/api/v1/admin/advertisements/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteAdvertisement(
        @Parameter(description = "UUID of the advertisement", required = true)
        @PathVariable UUID id
    ) {
        advertisementService.deleteAdvertisement(id);
        return ResponseEntity.noContent().build();
    }
}
