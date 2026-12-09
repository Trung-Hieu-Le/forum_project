package com.forum.comment;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.security.SecurityUtils;
import com.forum.shared.web.ApiResponse;
import com.forum.shared.web.PageableFactory;
import com.forum.shared.web.PaginationConstants;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
class CommentController {
    private final CommentService commentService;
    private final MessageUtil messageUtil;

    @GetMapping("/threads/{threadId}/comments")
    public ResponseEntity<ApiResponse> getCommentsByThread(
        @PathVariable Long threadId,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        log.info("Fetching comments: threadId={}, page={}, size={}", threadId, page, size);

        Pageable pageable = PageableFactory.of(page, size);
        Long userId = SecurityUtils.getCurrentUserId();
        Page<CommentResponse> comments = commentService.getCommentsByThread(threadId, pageable, userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("comment.fetch.success", null),
            comments
        ));
    }

    @PostMapping("/threads/{threadId}/comments")
    @PreAuthorize("hasAnyRole('USER', 'MODERATOR', 'ADMIN')")
    public ResponseEntity<ApiResponse> createComment(
        @PathVariable Long threadId,
        @Valid @RequestBody CommentCreateRequest request
    ) {
        log.info("Creating comment for thread: {}", threadId);

        Long userId = SecurityUtils.getCurrentUserId();
        CommentResponse comment = commentService.createComment(threadId, request, userId);

        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
            messageUtil.getMessage("comment.create.success", null),
            comment
        ));
    }

    @PutMapping("/comments/{id}")
    @PreAuthorize("hasAnyRole('USER', 'MODERATOR', 'ADMIN')")
    public ResponseEntity<ApiResponse> updateComment(
        @PathVariable Long id,
        @Valid @RequestBody CommentCreateRequest request
    ) {
        log.info("Updating comment: {}", id);

        Long userId = SecurityUtils.getCurrentUserId();
        CommentResponse comment = commentService.updateComment(id, request.body(), userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("comment.update.success", null),
            comment
        ));
    }

    @DeleteMapping("/comments/{id}")
    @PreAuthorize("hasAnyRole('USER', 'MODERATOR', 'ADMIN')")
    public ResponseEntity<ApiResponse> deleteComment(@PathVariable Long id) {
        log.info("Deleting comment: {}", id);

        Long userId = SecurityUtils.getCurrentUserId();
        commentService.deleteComment(id, userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("comment.delete.success", null),
            null
        ));
    }

    @PatchMapping("/comments/{id}/visibility")
    @PreAuthorize("hasAnyRole('USER', 'MODERATOR', 'ADMIN')")
    public ResponseEntity<ApiResponse> toggleCommentVisibility(@PathVariable Long id) {
        log.info("Toggling comment visibility: {}", id);

        Long userId = SecurityUtils.getCurrentUserId();
        CommentResponse comment = commentService.toggleCommentVisibility(id, userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("comment.visibility.success", null),
            comment
        ));
    }
}
