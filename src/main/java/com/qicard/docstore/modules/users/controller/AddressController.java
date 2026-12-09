package com.qicard.docstore.modules.users.controller;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.users.dto.AddressDTO;
import com.qicard.docstore.modules.users.dto.request.CreateAddressRequest;
import com.qicard.docstore.modules.users.entity.Address;
import com.qicard.docstore.modules.users.service.AddressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/addresses")
@RequiredArgsConstructor
@Tag(name = "Addresses", description = "User address management")
public class AddressController {

    private final AddressService addressService;

    @PostMapping
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "Create a new address")
    public ResponseEntity<AddressDTO> createAddress(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid @RequestBody CreateAddressRequest request) {

        AddressDTO created = addressService.createAddress(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "Get all user addresses")
    public ResponseEntity<List<AddressDTO>> getUserAddresses(@AuthenticationPrincipal DocStorePrincipal principal) {
        return ResponseEntity.ok(addressService.getUserAddresses(principal.userId()));
    }

    @GetMapping("/default")
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "Get default address")
    public ResponseEntity<AddressDTO> getDefaultAddress(@AuthenticationPrincipal DocStorePrincipal principal) {
        return ResponseEntity.ok(addressService.getDefaultAddress(principal.userId()));
    }

    @PutMapping("/{addressId}/default")
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "Set address as default")
    public ResponseEntity<AddressDTO> setDefaultAddress(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID addressId) {
        return ResponseEntity.ok(addressService.setDefaultAddress(principal.userId(), addressId));
    }

    @DeleteMapping("/{addressId}")
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "Delete address")
    public ResponseEntity<Void> deleteAddress(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID addressId) {
        addressService.deleteAddress(principal.userId(), addressId);
        return ResponseEntity.noContent().build();
    }
}