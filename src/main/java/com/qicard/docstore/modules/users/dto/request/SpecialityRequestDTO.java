package com.qicard.docstore.modules.users.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request DTO for creating or updating a speciality")
public class SpecialityRequestDTO {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Unique code of the speciality", example = "CARDIO")
    private String code;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Speciality nameEn in English", example = "Cardiology")
    private String nameEn;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Speciality nameEn in Arabic", example = "أمراض القلب")
    private String nameAr;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String imageUrl;

    @NotNull(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Whether the speciality is active", example = "true")
    private boolean isActive;

}