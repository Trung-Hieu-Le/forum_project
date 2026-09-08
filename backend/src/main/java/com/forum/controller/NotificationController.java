package com.forum.controller;

import com.forum.constant.PaginationConstants;
import com.forum.dto.response.ApiResponse;
import com.forum.dto.response.InboxNotificationResponse;
import com.forum.security.SecurityUtils;
import com.forum.service.NotificationService;
import com.forum.util.MessageUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@Slf4j
public class NotificationController {
    private final NotificationService notificationService;
    private final MessageUtil messageUtil;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> list(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        Long userId = SecurityUtils.getCurrentUserId();
        int pageSize = Math.min(size, PaginationConstants.MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(page, pageSize);
        Page<InboxNotificationResponse> notifications = notificationService.getNotifications(userId, pageable);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("notification.fetch.success", null),
            notifications
        ));
    }

    @GetMapping("/unread-count")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> unreadCount() {
        Long userId = SecurityUtils.getCurrentUserId();
        long count = notificationService.unreadCount(userId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("notification.unread.success", null),
            Map.of("unreadCount", count)
        ));
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> markRead(@PathVariable Long id) {
        Long userId = SecurityUtils.getCurrentUserId();
        InboxNotificationResponse notification = notificationService.markRead(id, userId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("notification.read.success", null),
            notification
        ));
    }

    @PostMapping("/read-all")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse> markAllRead() {
        Long userId = SecurityUtils.getCurrentUserId();
        int updated = notificationService.markAllRead(userId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("notification.readAll.success", null),
            Map.of("updated", updated)
        ));
    }
}
