// CaptainDTO.java
package com.qicard.docstore.modules.users.dto;

import com.qicard.docstore.common.constants.ValidationMessageKeys;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CaptainDTO {

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
    private String name;

    @NotBlank(message = ValidationMessageKeys.REQUIRED)
//    @Pattern(regexp = "^\\+(9647\\d{9}|20(10|11|12|15)\\d{8})$",
//            message = "Invalid phone number format")
    private String phone;

    private UUID merchantId;
}