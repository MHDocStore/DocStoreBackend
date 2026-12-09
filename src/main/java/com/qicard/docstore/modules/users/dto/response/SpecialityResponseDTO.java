package com.qicard.docstore.modules.users.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Response DTO for speciality with audit information")
public class SpecialityResponseDTO {

    @Schema(description = "Unique identifier of the speciality", example = "1")
    private UUID id;

    @Schema(description = "Unique code of the speciality", example = "CARDIO")
    private String code;

    @Schema(description = "Speciality nameEn in English", example = "Cardiology")
    private String nameEn;

    @Schema(description = "Speciality nameEn in Arabic", example = "أمراض القلب")
    private String nameAr;

    @Schema(description = "Image url")
    private String imageUrl;

    @Schema(description = "Whether the speciality is active", example = "true")
    private boolean isActive;

    @Schema(description = "Creation timestamp", example = "2024-01-15T10:30:00")
    private OffsetDateTime createdAt;

    @Schema(description = "Last update timestamp", example = "2024-01-15T10:30:00")
    private OffsetDateTime updatedAt;

}