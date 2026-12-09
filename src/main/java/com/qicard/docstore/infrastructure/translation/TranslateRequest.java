package com.qicard.docstore.infrastructure.translation;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import java.util.List;
import lombok.Data;

@Data
@Schema(description = "Text translation request")
public class TranslateRequest {
    @NotEmpty @Size(max = 5)
    private List<@NotBlank @Size(max = 5000) String> texts;

    @Pattern(regexp = "^(ar|en)$")
    private String source = "ar";

    @Pattern(regexp = "^(ar|en)$")
    private String target = "en";
}