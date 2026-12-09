package com.qicard.docstore.modules.notifications.controller;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.notifications.dto.response.NotificationResponse;
import com.qicard.docstore.modules.notifications.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notifications", description = "The authenticated user's in-app notification center")
@SecurityRequirement(name = "Bearer Authentication")
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get my notifications", description = "Title/body already localized to the `lang` header")
    public ResponseEntity<Page<NotificationResponse>> getMyNotifications(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @RequestHeader(value = "lang", defaultValue = "en") String lang,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<NotificationResponse> notifications = notificationService.getMyNotifications(
                principal.userId(), lang, PageRequest.of(page, size, Sort.by("createdAt").descending()));
        return ResponseEntity.ok(notifications);
    }

    @GetMapping("/unread-count")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Long> getUnreadCount(@AuthenticationPrincipal DocStorePrincipal principal) {
        return ResponseEntity.ok(notificationService.getUnreadCount(principal.userId()));
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mark one notification as read")
    public ResponseEntity<Void> markRead(
            @AuthenticationPrincipal DocStorePrincipal principal,
            @PathVariable UUID id) {
        notificationService.markRead(principal.userId(), id);
        return ResponseEntity.ok().build();
    }

    @PatchMapping("/read-all")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mark all of the current user's notifications as read")
    public ResponseEntity<Void> markAllRead(@AuthenticationPrincipal DocStorePrincipal principal) {
        notificationService.markAllRead(principal.userId());
        return ResponseEntity.ok().build();
    }
}
