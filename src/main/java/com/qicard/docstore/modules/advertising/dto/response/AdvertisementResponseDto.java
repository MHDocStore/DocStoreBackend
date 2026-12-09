package com.qicard.docstore.modules.advertising.dto.response;

import com.qicard.docstore.modules.advertising.enums.AdvertisementStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Column;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Advertisement data returned to both doctors (public view) and Admin (management view).
 * Doctors only receive {@code id}, {@code imageUrl}, and {@code redirectUrl}.
 * The full object is returned to Admin endpoints.
 */
@Schema(description = "Advertisement banner data")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdvertisementResponseDto {

    @Schema(description = "Unique identifier of the advertisement", example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
    private UUID id;

    private String titleEn;

    private String titleAr;

    @Schema(
        description = "URL of the banner image to display in the app",
        example = "https://storage.googleapis.com/docstore/ads/ramadan-banner.jpg"
    )
    private String imageUrl;

    private String type;

    private String value;

    @Schema(description = "Display order — lower value appears first", example = "1")
    private Integer displayOrder;

    @Schema(description = "Current status of the advertisement", example = "ACTIVE")
    private AdvertisementStatus status;
}
