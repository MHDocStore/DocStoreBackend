package com.qicard.docstore.modules.users.controller;

import com.qicard.docstore.modules.users.dto.request.SpecialityRequestDTO;
import com.qicard.docstore.modules.users.dto.response.SpecialityResponseDTO;
import com.qicard.docstore.modules.users.service.SpecialityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/specialities")
@RequiredArgsConstructor
@Tag(name = "Speciality Management", description = "Endpoints for managing medical specialities")
public class SpecialityController {

    private final SpecialityService specialityService;

    @PostMapping("/add")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Create speciality",
            description = "Creates a new medical speciality"
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Speciality created successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid input"),
            @ApiResponse(responseCode = "409", description = "Speciality already exists")
    })
    public ResponseEntity<SpecialityResponseDTO> createSpeciality(
            @Valid @RequestBody SpecialityRequestDTO request
    ) {

        SpecialityResponseDTO response = specialityService.createSpeciality(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get speciality by ID",
            description = "Retrieves a speciality by its UUID"
    )
    public ResponseEntity<SpecialityResponseDTO> getSpecialityById(
            @PathVariable UUID id
    ) {

        SpecialityResponseDTO response = specialityService.getSpecialityById(id);

        return ResponseEntity.ok(response);
    }

    // GET by Code
    @GetMapping("/code/{code}")
    @Operation(
            summary = "Get speciality by code",
            description = "Retrieves a speciality by its unique code"
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Speciality found"),
            @ApiResponse(responseCode = "404", description = "Speciality not found")
    })
    public ResponseEntity<SpecialityResponseDTO> getSpecialityByCode(
            @Parameter(description = "Speciality code", example = "CARDIO")
            @PathVariable String code
    ) {
        SpecialityResponseDTO response = specialityService.getSpecialityByCode(code);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    @Operation(
            summary = "Get all specialities",
            description = "Retrieves all specialities"
    )
    public ResponseEntity<List<SpecialityResponseDTO>> getAllSpecialities() {

        List<SpecialityResponseDTO> response =
                specialityService.getAllSpecialties();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/active")
    @Operation(
            summary = "Get active specialities",
            description = "Retrieves only active specialities"
    )
    public ResponseEntity<List<SpecialityResponseDTO>> getActiveSpecialities() {

        List<SpecialityResponseDTO> response =
                specialityService.getActiveSpecialties();

        return ResponseEntity.ok(response);
    }

    // Search by code
    @GetMapping("/search")
    @Operation(
            summary = "Search specialities by code",
            description = "Searches specialities by code (case-insensitive, partial match)"
    )
    public ResponseEntity<List<SpecialityResponseDTO>> searchSpecialitiesByCode(
            @Parameter(description = "Code to search for", example = "CARD")
            @RequestParam String code
    ) {
        List<SpecialityResponseDTO> response = specialityService.searchSpecialitiesByCode(code);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}/update")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Update speciality",
            description = "Updates an existing speciality"
    )
    public ResponseEntity<SpecialityResponseDTO> updateSpeciality(
            @PathVariable UUID id,
            @Valid @RequestBody SpecialityRequestDTO request
    ) {

        SpecialityResponseDTO response =
                specialityService.updateSpeciality(id, request);

        return ResponseEntity.ok(response);
    }

    // UPDATE by Code
    @PutMapping("/code/{code}/update")
    @Operation(
            summary = "Update speciality by code",
            description = "Updates an existing speciality by its code"
    )
    public ResponseEntity<SpecialityResponseDTO> updateSpecialityByCode(
            @Parameter(description = "Speciality code", example = "CARDIO")
            @PathVariable String code,
            @Valid @RequestBody SpecialityRequestDTO request
    ) {
        // First get the speciality by code to get its ID
        SpecialityResponseDTO existing = specialityService.getSpecialityByCode(code);
        SpecialityResponseDTO response = specialityService.updateSpeciality(existing.getId(), request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Soft delete speciality",
            description = "Soft deletes a speciality"
    )
    public ResponseEntity<Void> deleteSpeciality(
            @Parameter(description = "Speciality UUID")
            @PathVariable UUID id
    ) {

        specialityService.deleteSpeciality(id);

        return ResponseEntity.noContent().build();
    }


    // DELETE by Code (soft delete)
    @DeleteMapping("/code/{code}")
    @Operation(
            summary = "Soft delete speciality by code",
            description = "Soft deletes a speciality by its code"
    )
    public ResponseEntity<Void> deleteSpecialityByCode(
            @Parameter(description = "Speciality code", example = "CARDIO")
            @PathVariable String code
    ) {
        specialityService.deleteSpecialityByCode(code);
        return ResponseEntity.noContent().build();
    }
    
    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Activate speciality",
            description = "Activates a speciality"
    )
    public ResponseEntity<SpecialityResponseDTO> activateSpeciality(
            @PathVariable UUID id
    ) {

        SpecialityResponseDTO response =
                specialityService.activateSpeciality(id);

        return ResponseEntity.ok(response);
    }

    // ACTIVATE by Code (NEW)
    @PatchMapping("/code/{code}/activate")
    @Operation(
            summary = "Activate speciality by code",
            description = "Activates a speciality by its code"
    )
    public ResponseEntity<SpecialityResponseDTO> activateSpecialityByCode(
            @Parameter(description = "Speciality code", example = "CARDIO")
            @PathVariable String code
    ) {
        SpecialityResponseDTO response = specialityService.activateSpecialityByCode(code);
        return ResponseEntity.ok(response);
    }


    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Deactivate speciality",
            description = "Deactivates a speciality"
    )
    public ResponseEntity<SpecialityResponseDTO> deactivateSpeciality(
            @PathVariable UUID id
    ) {

        SpecialityResponseDTO response =
                specialityService.deactivateSpeciality(id);

        return ResponseEntity.ok(response);
    }

    // DEACTIVATE by Code
    @PatchMapping("/code/{code}/deactivate")
    @Operation(
            summary = "Deactivate speciality by code",
            description = "Deactivates a speciality by its code"
    )
    public ResponseEntity<SpecialityResponseDTO> deactivateSpecialityByCode(
            @Parameter(description = "Speciality code", example = "CARDIO")
            @PathVariable String code
    ) {
        SpecialityResponseDTO response = specialityService.deactivateSpecialityByCode(code);
        return ResponseEntity.ok(response);
    }

}