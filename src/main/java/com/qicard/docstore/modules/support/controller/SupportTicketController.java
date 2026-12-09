package com.qicard.docstore.modules.support.controller;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.support.dto.request.*;
import com.qicard.docstore.modules.support.dto.response.StaffOptionResponse;
import com.qicard.docstore.modules.support.dto.response.TicketResponse;
import com.qicard.docstore.modules.support.dto.response.TicketStatsResponse;
import com.qicard.docstore.modules.support.service.SupportTicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/support/tickets")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Support Tickets", description = "APIs for raising and managing support tickets")
@SecurityRequirement(name = "Bearer Authentication")
public class SupportTicketController {

    private final SupportTicketService ticketService;

    // ==================== RAISER (any authenticated user) ====================

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Raise a support ticket", description = "Any authenticated user (doctor or merchant) can open a ticket with a complaint")
    public ResponseEntity<TicketResponse> createTicket(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid @RequestBody CreateTicketRequest request) {
        log.info("Creating ticket for user: {}", principal.userId());
        TicketResponse response = ticketService.createTicket(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/mine")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get my tickets", description = "Tickets raised by the authenticated user")
    public ResponseEntity<Page<TicketResponse>> getMyTickets(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ticketService.getMyTickets(principal.userId(), page, size));
    }

    @GetMapping("/{ticketId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get ticket detail", description = "The complaint, plus staff's reply once given. Non-staff callers only see their own ticket.")
    public ResponseEntity<TicketResponse> getTicket(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID ticketId) {
        return ResponseEntity.ok(ticketService.getTicket(ticketId, principal));
    }

    // ==================== STAFF (SUPPORT / ADMIN) ====================

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Ticket queue (staff)", description = "All tickets in the system with filters")
    public ResponseEntity<Page<TicketResponse>> listTickets(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid TicketFilterRequest filter,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ticketService.listTickets(filter, principal, page, size));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Ticket counters (staff dashboard)")
    public ResponseEntity<TicketStatsResponse> getStats(@AuthenticationPrincipal DocStorePrincipal principal) {
        return ResponseEntity.ok(ticketService.getStats(principal));
    }

    @GetMapping("/staff")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Assignable staff", description = "SUPPORT/ADMIN users for the \"assign this ticket to...\" dropdown. " +
            "Requires SUPPORT_ASSIGN_TICKETS — this is the same permission that gates handing a ticket to someone else.")
    public ResponseEntity<List<StaffOptionResponse>> listAssignableStaff(@AuthenticationPrincipal DocStorePrincipal principal) {
        return ResponseEntity.ok(ticketService.listAssignableStaff(principal));
    }

    @PatchMapping("/{ticketId}/assign")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Assign ticket", description = "Omit assigneeId in the body to self-assign. Moves OPEN to IN_PROGRESS.")
    public ResponseEntity<TicketResponse> assignTicket(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID ticketId,
            @RequestBody(required = false) AssignTicketRequest request) {
        return ResponseEntity.ok(ticketService.assignTicket(
                ticketId, request != null ? request : AssignTicketRequest.builder().build(), principal));
    }

    @PatchMapping("/{ticketId}/reply")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPPORT')")
    @Operation(summary = "Reply and close", description = "Staff's single reply — posting it closes the ticket. There is no back-and-forth thread.")
    public ResponseEntity<TicketResponse> replyAndClose(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID ticketId,
            @Valid @RequestBody ReplyTicketRequest request) {
        return ResponseEntity.ok(ticketService.replyAndClose(ticketId, request, principal));
    }
}
