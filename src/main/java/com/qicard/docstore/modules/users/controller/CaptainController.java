// CaptainController.java
package com.qicard.docstore.modules.users.controller;

import com.qicard.docstore.modules.users.dto.CaptainDTO;
import com.qicard.docstore.modules.users.entity.Captain;
import com.qicard.docstore.modules.users.service.CaptainService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/captains")
@RequiredArgsConstructor
public class CaptainController {

    private final CaptainService captainService;

    /**
     * Add a new captain
     * If merchant ID is provided in DTO, the captain will be associated with that merchant
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT', 'MERCHANT')")
    public ResponseEntity<Captain> addCaptain(@Valid @RequestBody CaptainDTO captainDTO,
                                              @RequestHeader(value = "lang", defaultValue = "en") String lang) {
        Captain captain = captainService.addCaptain(captainDTO, lang);
        return new ResponseEntity<>(captain, HttpStatus.CREATED);
    }

    /**
     * Get all captains (regardless of merchant)
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    public ResponseEntity<List<Captain>> getAllCaptains() {
        List<Captain> captains = captainService.getAllCaptains();
        return ResponseEntity.ok(captains);
    }

    /**
     * Get all captains associated with a specific merchant
     */
    @GetMapping("/merchant/{merchantId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT') or (hasRole('MERCHANT') and @merchantSecurity.isOwner(authentication, #merchantId))")
    public ResponseEntity<List<Captain>> getCaptainsByMerchant(@PathVariable UUID merchantId,
                                                               @RequestHeader(value = "lang", defaultValue = "en") String lang) {
        List<Captain> captains = captainService.getCaptainsByMerchantId(merchantId, lang);
        return ResponseEntity.ok(captains);
    }

    /**
     * Get a single captain by ID
     */
    @GetMapping("/{phone}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT', 'MERCHANT')")
    public ResponseEntity<Captain> getCaptainByPhone(@PathVariable String phone, @RequestHeader(value = "lang", defaultValue = "en") String lang) {
        Captain captain = captainService.getCaptainByPhone(phone, lang);
        return ResponseEntity.ok(captain);
    }
}