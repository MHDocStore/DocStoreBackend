package com.qicard.docstore.modules.users.dto;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Address DTO for creating/updating addresses")
public class AddressDTO {

    @Schema(description = "Address ID (auto-generated for creation, required for update)")
    private UUID id;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Human-readable label", example = "Home", required = true)
    private String label;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Complete formatted address", required = true, 
            example = "123 Main Street, Apartment 4B, Cairo, Egypt")
    private String fullAddress;
    
    @Schema(description = "Governorate/State", example = "Cairo")
    private String governorate;
    
    @Schema(description = "Latitude coordinate", example = "30.0444")
    private BigDecimal lat;
    
    @Schema(description = "Longitude coordinate", example = "31.2357")
    private BigDecimal lng;
    
    @Schema(description = "Set as default address", example = "false")
    @Builder.Default
    private boolean defaultAddress = false;
}