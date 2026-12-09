package com.forum.admin;

import com.forum.comment.CommentResponse;
import com.forum.moderation.ModerationLogResponse;
import com.forum.moderation.ModerationTargetType;
import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.security.SecurityUtils;
import com.forum.shared.web.ApiResponse;
import com.forum.shared.web.PageableFactory;
import com.forum.shared.web.PaginationConstants;
import com.forum.thread.ThreadResponse;
import com.forum.thread.ThreadStatus;
import com.forum.thread.Visibility;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/moderation")
@RequiredArgsConstructor
class AdminModerationController {

    private final AdminModerationService adminModerationService;
    private final MessageUtil messageUtil;

    @GetMapping("/threads")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> listThreads(
        @RequestParam(required = false) ThreadStatus status,
        @RequestParam(required = false) Visibility visibility,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        Pageable pageable = PageableFactory.of(page, size);
        Page<ThreadResponse> threads = adminModerationService.listThreads(status, visibility, pageable);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.moderation.threads.success", null),
            threads
        ));
    }

    @GetMapping("/comments")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> listHiddenComments(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        Pageable pageable = PageableFactory.of(page, size);
        Page<CommentResponse> comments = adminModerationService.listHiddenComments(pageable);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.moderation.comments.success", null),
            comments
        ));
    }

    @PatchMapping("/threads/{id}/pin")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> pinThread(
        @PathVariable Long id,
        @Valid @RequestBody AdminPinThreadRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage(request.pinned() ? "admin.thread.pinned" : "admin.thread.unpinned", null),
            adminModerationService.setPinned(id, request.pinned(), SecurityUtils.getCurrentUserId())
        ));
    }

    @PatchMapping("/threads/{id}/visibility")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> toggleThreadVisibility(@PathVariable Long id) {
        Long actorId = SecurityUtils.getCurrentUserId();
        ThreadResponse thread = adminModerationService.toggleThreadVisibility(id, actorId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.moderation.thread.visibility.updated", null),
            thread
        ));
    }

    @PatchMapping("/threads/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> updateThreadStatus(
        @PathVariable Long id,
        @Valid @RequestBody AdminUpdateThreadStatusRequest request
    ) {
        Long actorId = SecurityUtils.getCurrentUserId();
        ThreadResponse thread = adminModerationService.updateThreadStatus(id, request, actorId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.moderation.thread.status.updated", null),
            thread
        ));
    }

    @DeleteMapping("/threads/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> deleteThread(@PathVariable Long id) {
        Long actorId = SecurityUtils.getCurrentUserId();
        adminModerationService.deleteThread(id, actorId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.moderation.thread.deleted", null),
            null
        ));
    }

    @PatchMapping("/comments/{id}/visibility")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> toggleCommentVisibility(@PathVariable Long id) {
        Long actorId = SecurityUtils.getCurrentUserId();
        CommentResponse comment = adminModerationService.toggleCommentVisibility(id, actorId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.moderation.comment.visibility.updated", null),
            comment
        ));
    }

    @DeleteMapping("/comments/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> deleteComment(@PathVariable Long id) {
        Long actorId = SecurityUtils.getCurrentUserId();
        adminModerationService.deleteComment(id, actorId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.moderation.comment.deleted", null),
            null
        ));
    }

    @GetMapping("/logs")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> listLogs(
        @RequestParam(required = false) Long actorId,
        @RequestParam(required = false) ModerationTargetType targetType,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        Pageable pageable = PageableFactory.of(page, size);
        Page<ModerationLogResponse> logs = adminModerationService.listLogs(actorId, targetType, pageable);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.moderation.logs.success", null),
            logs
        ));
    }
}
