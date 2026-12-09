package com.qicard.docstore.infrastructure.translation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Translation")
@RestController
@RequestMapping("/api/v1/translate")
@RequiredArgsConstructor
public class TranslationController {

    private final TranslationService translationService;

    @Operation(summary = "Translate short texts (used for product name/description)")
    @PreAuthorize("hasAnyRole('MERCHANT','SALES_REP','SUPPORT','ADMIN')")
    @PostMapping
    public ResponseEntity<TranslateResponse> translate(
            @Valid @RequestBody TranslateRequest request,
            @RequestHeader(value = "Accept-Language", defaultValue = "ar") String lang) {
        return ResponseEntity.ok(translationService.translate(request, lang));
    }
}