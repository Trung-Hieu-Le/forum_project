package com.forum.thread;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.security.SecurityUtils;
import com.forum.shared.web.ApiResponse;
import com.forum.shared.web.PageableFactory;
import com.forum.shared.web.PaginationConstants;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/threads")
@RequiredArgsConstructor
@Slf4j
class ThreadController {
    private final ThreadService threadService;
    private final ThreadQueryService threadQueryService;
    private final MessageUtil messageUtil;

    @GetMapping
    public ResponseEntity<ApiResponse> getThreads(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size,
        @RequestParam(defaultValue = "createdAt") String sortBy,
        @RequestParam(defaultValue = "DESC") String sortDir
    ) {
        log.info("Fetching threads: page={}, size={}, sortBy={}, sortDir={}", page, size, sortBy, sortDir);

        Sort.Direction direction = ThreadSortFields.resolveDirection(sortDir);
        String safeSortBy = ThreadSortFields.resolve(sortBy);
        Pageable pageable = PageableFactory.of(page, size, Sort.by(direction, safeSortBy));

        Long userId = SecurityUtils.getCurrentUserId();
        Page<ThreadResponse> threads = threadQueryService.getThreads(pageable, userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.fetch.success", null),
            threads
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse> getThreadById(@PathVariable Long id, HttpServletRequest request) {
        log.info("Fetching thread by id: {}", id);

        Long userId = SecurityUtils.getCurrentUserId();
        ThreadResponse thread = threadQueryService.getThreadById(id, userId,
            userId != null ? "u:" + userId : "ip:" + request.getRemoteAddr());

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.fetch.success", null),
            thread
        ));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('USER', 'MODERATOR', 'ADMIN')")
    public ResponseEntity<ApiResponse> createThread(@Valid @RequestBody ThreadCreateRequest request) {
        log.info("Creating thread");

        Long userId = SecurityUtils.getCurrentUserId();
        ThreadResponse thread = threadService.createThread(request, userId);

        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
            messageUtil.getMessage("thread.create.success", null),
            thread
        ));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('USER', 'MODERATOR', 'ADMIN')")
    public ResponseEntity<ApiResponse> updateThread(
        @PathVariable Long id,
        @Valid @RequestBody ThreadUpdateRequest request
    ) {
        log.info("Updating thread: {}", id);

        Long userId = SecurityUtils.getCurrentUserId();
        ThreadResponse thread = threadService.updateThread(id, request, userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.update.success", null),
            thread
        ));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('USER', 'MODERATOR', 'ADMIN')")
    public ResponseEntity<ApiResponse> deleteThread(@PathVariable Long id) {
        log.info("Deleting thread: {}", id);

        Long userId = SecurityUtils.getCurrentUserId();
        threadService.deleteThread(id, userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.delete.success", null),
            null
        ));
    }

    @PatchMapping("/{id}/visibility")
    @PreAuthorize("hasAnyRole('USER', 'MODERATOR', 'ADMIN')")
    public ResponseEntity<ApiResponse> toggleThreadVisibility(@PathVariable Long id) {
        log.info("Toggling thread visibility: {}", id);

        Long userId = SecurityUtils.getCurrentUserId();
        ThreadResponse thread = threadService.toggleThreadVisibility(id, userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.visibility.success", null),
            thread
        ));
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse> searchThreads(
        @RequestParam String q,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        log.info("Searching threads: q={}, page={}, size={}", q, page, size);

        Pageable pageable = PageableFactory.of(page, size);
        Long userId = SecurityUtils.getCurrentUserId();
        Page<ThreadResponse> threads = threadQueryService.searchThreads(q, pageable, userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.search.success", null),
            threads
        ));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<ApiResponse> getUserThreads(
        @PathVariable Long userId,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        log.info("Fetching user threads: userId={}, page={}, size={}", userId, page, size);

        Pageable pageable = PageableFactory.of(page, size);
        Long callerUserId = SecurityUtils.getCurrentUserId();
        Page<ThreadResponse> threads = threadQueryService.getUserThreads(userId, pageable, callerUserId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.fetch.success", null),
            threads
        ));
    }
}
