package com.qicard.docstore.modules.installments.controller;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.installments.dto.request.InstallmentConfirmRequest;
import com.qicard.docstore.modules.installments.dto.request.InstallmentValidateRequest;
import com.qicard.docstore.modules.installments.dto.response.InstallmentEligibilityResponse;
import com.qicard.docstore.modules.installments.dto.response.InstallmentValidateResponse;
import com.qicard.docstore.modules.installments.service.InstallmentService;
import com.qicard.docstore.modules.orders.dto.response.OrderResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Wraps AQSATI's "Installment Creation" third-party flow (https://dev.aqsati.iq/) —
 * called in sequence at checkout when the doctor pays by installments:
 * eligibility → validate (sends OTP) → confirm (creates the order).
 *
 * Base path: /api/v1/installments
 */
@RestController
@RequestMapping("/api/v1/installments")
@RequiredArgsConstructor
@Tag(name = "Installments", description = "AQSATI installment-creation checkout flow")
//@SecurityRequirement(name = "bearerAuth")
public class InstallmentController {

    private final InstallmentService installmentService;

    @Operation(
            summary = "Check installment eligibility for the current cart",
            description = "Uses the doctor's saved QICardID to check eligibility with AQSATI. " +
                    "Failss with QI_CARD_ID_REQUIRED if no QICardID is set on the profile yet."
    )
    @GetMapping("/eligibility")
    //    @PreAuthorize("hasRole('DOCTOR')")
//    public ResponseEntity<String> checkEligibility() {
//        String raw = installmentService.checkEligibility(null);
//        return ResponseEntity.ok()
//                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
//                .body(raw);
//    }
    public ResponseEntity<InstallmentEligibilityResponse> checkEligibility(
            @AuthenticationPrincipal DocStorePrincipal principal
    ) {
        return ResponseEntity.ok(installmentService.checkEligibility(principal.userId()));
    }

    @Operation(
            summary = "Validate the chosen month count and trigger the OTP SMS",
            description = "Call after /eligibility with the sessionId it returned and the chosen countOfMonth."
    )
    @PostMapping("/validate")
//    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<InstallmentValidateResponse> validate(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid @RequestBody InstallmentValidateRequest request
    ) {
        return ResponseEntity.ok(installmentService.validate(principal.userId(), request));
    }

    @Operation(
            summary = "Confirm with the OTP and create the order",
            description = "Finalizes the AQSATI installment and, on success, creates the order — " +
                    "same as POST /api/v1/orders but with paymentType=INSTALLMENT."
    )
    @PostMapping("/confirm")
//    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<OrderResponse> confirm(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid @RequestBody InstallmentConfirmRequest request
    ) {
        return ResponseEntity.ok(installmentService.confirm(principal.userId(), request));
    }
}
