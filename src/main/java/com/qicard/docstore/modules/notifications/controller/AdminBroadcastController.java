package com.qicard.docstore.modules.notifications.controller;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.notifications.dto.request.BroadcastRequest;
import com.qicard.docstore.modules.notifications.dto.response.BroadcastResponse;
import com.qicard.docstore.modules.notifications.service.AdminBroadcastService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/notifications/broadcast")
@RequiredArgsConstructor
@Tag(name = "Admin Broadcast Notifications", description = "Send a push notification to every doctor at once (ADMIN_BULK_NOTIFICATIONS feature)")
@SecurityRequirement(name = "Bearer Authentication")
public class AdminBroadcastController {

    private final AdminBroadcastService broadcastService;

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Send a broadcast", description = "Sends title/body to every active doctor — no deep link, tapping it just opens the app")
    public ResponseEntity<BroadcastResponse> send(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @Valid @RequestBody BroadcastRequest request) {
        BroadcastResponse response = broadcastService.sendBroadcast(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Broadcast history", description = "Previously sent broadcasts, newest first")
    public ResponseEntity<Page<BroadcastResponse>> getHistory(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<BroadcastResponse> history = broadcastService.getHistory(
                principal.userId(), PageRequest.of(page, size, Sort.by("createdAt").descending()));
        return ResponseEntity.ok(history);
    }
}
