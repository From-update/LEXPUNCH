package com.lexiontech.lexpunch.controller;

import com.lexiontech.lexpunch.common.ApiResponse;
import com.lexiontech.lexpunch.common.PageResponse;
import com.lexiontech.lexpunch.domain.NotificationEntity;
import com.lexiontech.lexpunch.security.LexPunchPrincipal;
import com.lexiontech.lexpunch.service.NotificationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "In-app and Firebase push notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<NotificationEntity>> listMine(
        @AuthenticationPrincipal LexPunchPrincipal principal,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "30") int size
    ) {
        return ApiResponse.ok(PageResponse.from(notificationService.listForUser(principal.getUserId(), PageRequest.of(page, size))));
    }

    @GetMapping("/unread-count")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Long>> unreadCount(@AuthenticationPrincipal LexPunchPrincipal principal) {
        return ApiResponse.ok(Map.of("unreadCount", notificationService.unreadCount(principal.getUserId())));
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<NotificationEntity> markRead(
        @PathVariable UUID id,
        @AuthenticationPrincipal LexPunchPrincipal principal
    ) {
        return ApiResponse.ok(notificationService.markRead(id, principal.getUserId()));
    }
}
