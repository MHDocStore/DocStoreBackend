package com.qicard.docstore.modules.users.dto.request;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request to update an existing address")
public class UpdateAddressRequest {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Address label", example = "Work Clinic")
    private String label;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    @Schema(description = "Full address text", example = "45 Nile Street, Dokki, Giza")
    private String fullAddress;
    
    @Schema(description = "Governorate", example = "Giza")
    private String governorate;
    
    @Schema(description = "Latitude", example = "30.0123")
    private BigDecimal lat;
    
    @Schema(description = "Longitude", example = "31.2123")
    private BigDecimal lng;
    
    @Schema(description = "Set as default address", example = "false")
    private boolean defaultAddress;
}