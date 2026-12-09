package com.qicard.docstore.modules.catalog.controller;

import com.qicard.docstore.modules.catalog.dto.BrandDTO;
import com.qicard.docstore.modules.catalog.service.BrandService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog/brands")
@RequiredArgsConstructor
@Tag(name = "Brands", description = "Brand management endpoints — accessible by ADMIN, SUPPORT, SALES_REP, and MERCHANT roles")
@SecurityRequirement(name = "bearerAuth")
public class BrandController {

    private final BrandService brandService;

    // ── CREATE ────────────────────────────────────────────────────────────────

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT', 'SALES_REP')")
    @Operation(
            summary = "Create a new brand",
            description = "Creates a new brand. Accessible by ADMIN, SUPPORT, and SALES_REP roles."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Brand created successfully",
                    content = @Content(schema = @Schema(implementation = BrandDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "409", description = "Brand nameEn already exists"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ResponseEntity<BrandDTO> create(@Valid @RequestBody BrandDTO request) {
        BrandDTO created = brandService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    // ── GET ONE ───────────────────────────────────────────────────────────────

    @GetMapping("/{id}")
    @Operation(
            summary = "Get brand by ID",
            description = "Returns a single brand by its UUID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Brand found",
                    content = @Content(schema = @Schema(implementation = BrandDTO.class))),
            @ApiResponse(responseCode = "404", description = "Brand not found"),
            @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    public ResponseEntity<BrandDTO> getById(
            @Parameter(description = "Brand UUID", required = true)
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(brandService.getById(id));
    }

    // ── GET ALL ───────────────────────────────────────────────────────────────

    @GetMapping
    @Operation(
            summary = "List all brands",
            description = "Returns a paginated list of brands. Supports optional nameEn search."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Brands retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    public ResponseEntity<Page<BrandDTO>> getAll(
            @Parameter(description = "Optional search term to filter brands by nameEn")
            @RequestParam(required = false) String search,

            @Parameter(description = "Page number (0-indexed)", example = "0")
            @RequestParam(defaultValue = "0") int page,

            @Parameter(description = "Number of items per page", example = "20")
            @RequestParam(defaultValue = "20") int size,

            @Parameter(description = "Sort field", example = "name")
            @RequestParam(defaultValue = "name") String sortBy,

            @Parameter(description = "Sort direction: asc or desc", example = "asc")
            @RequestParam(defaultValue = "asc") String sortDir
    ) {
        Sort sort = sortDir.equalsIgnoreCase("desc")
                ? Sort.by(sortBy).descending()
                : Sort.by(sortBy).ascending();

        Pageable pageable = PageRequest.of(page, size, sort);
        return ResponseEntity.ok(brandService.getAll(search, pageable));
    }

    // ── UPDATE ────────────────────────────────────────────────────────────────

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT', 'SALES_REP')")
    @Operation(
            summary = "Update a brand",
            description = "Updates an existing brand by its UUID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Brand updated successfully",
                    content = @Content(schema = @Schema(implementation = BrandDTO.class))),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "404", description = "Brand not found"),
            @ApiResponse(responseCode = "409", description = "Brand nameEn already exists"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ResponseEntity<BrandDTO> update(
            @Parameter(description = "Brand UUID", required = true)
            @PathVariable UUID id,
            @Valid @RequestBody BrandDTO request
    ) {
        return ResponseEntity.ok(brandService.update(id, request));
    }

    // ── DELETE ────────────────────────────────────────────────────────────────

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(
            summary = "Soft-delete a brand",
            description = "Soft-deletes a brand by setting its deletedAt timestamp. Only ADMIN and SUPPORT can delete."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Brand deleted successfully"),
            @ApiResponse(responseCode = "404", description = "Brand not found"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "403", description = "Forbidden")
    })
    public ResponseEntity<Void> delete(
            @Parameter(description = "Brand UUID", required = true)
            @PathVariable UUID id
    ) {
        brandService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
