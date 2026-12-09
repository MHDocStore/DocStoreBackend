package com.qicard.docstore.modules.orders.controller;

import com.qicard.docstore.common.utils.Util;
import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.orders.dto.request.AddCartItemRequest;
import com.qicard.docstore.modules.orders.dto.request.CreateCartRequest;
import com.qicard.docstore.modules.orders.dto.request.UpdateCartItemRequest;
import com.qicard.docstore.modules.orders.dto.response.CartResponse;
import com.qicard.docstore.modules.orders.dto.response.CartValidationResponse;
import com.qicard.docstore.modules.orders.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * REST controller for the doctor's shopping cart.
 *
 * All endpoints require a valid JWT with role DOCTOR.
 * The doctor's UUID is extracted from the JWT subject claim (sub).
 *
 * Base path: /api/v1/cart
 */
@RestController
@RequestMapping("/api/v1/cart")
@RequiredArgsConstructor
@Tag(name = "Cart", description = "Doctor shopping cart management — add, update, remove items and validate before checkout")
@SecurityRequirement(name = "bearerAuth")
public class CartController {

    private final CartService cartService;

    // ─────────────────────────────────────────────────────────────────────────
    // GET CART
    // ─────────────────────────────────────────────────────────────────────────

    @Operation(
            summary = "Get active cart",
            description = "Returns the doctor's current active cart grouped by merchant. Returns an empty cart if none exists."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cart retrieved successfully",
                    content = @Content(schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "401", description = "Unauthorized — invalid or missing JWT"),
            @ApiResponse(responseCode = "403", description = "Forbidden — only DOCTOR role can access cart")
    })
    @GetMapping
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<CartResponse> getCart(
            @AuthenticationPrincipal DocStorePrincipal principal
    ) {
        return ResponseEntity.ok(cartService.getCart(principal.userId()));
    }


    // ─────────────────────────────────────────────────────────────────────────
    // CREATE CART
    // ─────────────────────────────────────────────────────────────────────────
    @PostMapping("/create")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<CartResponse> createCart(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid @RequestBody CreateCartRequest request) {

        CartResponse cart = cartService.createCart(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(cart);
    }


    // ─────────────────────────────────────────────────────────────────────────
    // ADD ITEM
    // ─────────────────────────────────────────────────────────────────────────

    @Operation(
            summary = "Add item to cart",
            description = """
                    Adds a product unit to the active cart.
                    If the same product unit already exists in the cart, the quantity is incremented.
                    The snapshotPrice is locked at the current unit price at the moment of adding.
                    Stock is checked — request is rejected if available stock is insufficient.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Item added. Returns the updated cart.",
                    content = @Content(schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request body (validation error)"),
            @ApiResponse(responseCode = "404", description = "Product unit not found"),
            @ApiResponse(responseCode = "409", description = "Insufficient stock or product not available for purchase")
    })
    @PostMapping("/items")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<CartResponse> addItem(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid @RequestBody AddCartItemRequest request) {

        CartResponse cart = cartService.addItem(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(cart);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UPDATE ITEM
    // ─────────────────────────────────────────────────────────────────────────

    @Operation(
            summary = "Update cart item quantity",
            description = """
                    Updates the quantity (and optionally the buyer note) of an existing cart item.
                    Re-checks stock availability against the new quantity.
                    To remove an item entirely, use DELETE /api/v1/cart/items/{itemId}.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Item updated. Returns the updated cart.",
                    content = @Content(schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request body"),
            @ApiResponse(responseCode = "404", description = "Cart or cart item not found"),
            @ApiResponse(responseCode = "409", description = "Insufficient stock")
    })
    @PutMapping("/items/{itemId}")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<CartResponse> updateItem(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Parameter(description = "Cart item ID to update", required = true)
            @PathVariable UUID itemId,
            @Valid @RequestBody UpdateCartItemRequest request) {
        return ResponseEntity.ok(cartService.updateItem(principal.userId(), itemId, request));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // REMOVE ITEM
    // ─────────────────────────────────────────────────────────────────────────

    @Operation(
            summary = "Remove item from cart",
            description = "Removes a single item from the cart. Returns the updated cart after removal."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Item removed. Returns the updated cart.",
                    content = @Content(schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "404", description = "Cart or cart item not found")
    })
    @DeleteMapping("/items/{itemId}")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<CartResponse> removeItem(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Parameter(description = "Cart item ID to remove", required = true)
            @PathVariable UUID itemId) {

        return ResponseEntity.ok(cartService.removeItem(principal.userId(), itemId));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // VALIDATE CART (pre-checkout)
    // ─────────────────────────────────────────────────────────────────────────

    @Operation(
            summary = "Validate cart before checkout",
            description = """
                    MUST be called immediately before initiating checkout.
                    
                    Re-fetches live prices and stock for every cart item and checks for:
                    - Price changes: items where the merchant changed the price since the doctor added them.
                    - Stock shortfalls: items where available stock is now less than the requested quantity.
                    
                    Response:
                    - valid = true  → cart is clean, proceed to POST /api/v1/orders immediately.
                    - valid = false → show priceChanges and outOfStockItems to the doctor.
                      The doctor must confirm price changes. Out-of-stock items must be removed before retrying.
                    
                    This endpoint does NOT update the snapshotPrices in the database.
                    The doctor's explicit confirmation is required before any price is accepted.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Validation complete — check the 'valid' field",
                    content = @Content(schema = @Schema(implementation = CartValidationResponse.class))),
            @ApiResponse(responseCode = "404", description = "No active cart found")
    })
    @PostMapping("/validate")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<CartValidationResponse> validateCart(
            @AuthenticationPrincipal DocStorePrincipal principal
    ) {
        return ResponseEntity.ok(cartService.validateCart(principal.userId()));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // HELPER
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Extracts the doctor's UUID from the JWT subject claim.
     *
     * The JWT 'sub' claim contains the user UUID as a string (set by JwtUtil at token creation).
     * Authentication.getName() returns the value of 'sub'.
     */
//    private UUID extractUserId(Authentication authentication) {
//        return Util.extractUserId(authentication);
//    }
}
