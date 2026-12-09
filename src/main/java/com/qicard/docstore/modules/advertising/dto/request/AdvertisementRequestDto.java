package com.qicard.docstore.modules.advertising.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import com.qicard.docstore.modules.advertising.enums.AdvertisementStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import jakarta.validation.constraints.*;
import lombok.*;

/**
 * Payload used by Admin to create or update an advertisement.
 */
@Schema(description = "Request body for creating or updating an advertisement banner")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdvertisementRequestDto {

    @Schema(
        description = "Internal label for this ad (not shown to doctors)",
        example = "Ramadan Campaign 2025"
    )
    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Size(max = 255, message = ValidationMessageKeys.TOO_LONG)
    private String titleEn;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Size(max = 255, message = ValidationMessageKeys.TOO_LONG)
    private String titleAr;

    @Schema(
        description = "Full URL of the banner image (Firebase Storage / CDN)",
        example = "https://storage.googleapis.com/docstore/ads/ramadan-banner.jpg"
    )
    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Size(max = 2048, message = ValidationMessageKeys.TOO_LONG)
    @Pattern(
        regexp = "^https://.*",
        message = ValidationMessageKeys.INVALID_FORMAT
    )
    private String imageUrl;

    private String type;

    private String value;

    @Schema(
        description = "Display order — lower value appears first in the app feed",
        example = "1"
    )
    @Min(value = 0, message = ValidationMessageKeys.MIN_VALUE)
    @Builder.Default
    private Integer displayOrder = 0;

    @Schema(
        description = "Ad status. Defaults to ACTIVE when creating.",
        example = "ACTIVE",
        allowableValues = {"ACTIVE", "INACTIVE"}
    )
    private AdvertisementStatus status;
}
