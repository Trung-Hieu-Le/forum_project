package com.forum.controller;

import com.forum.constant.PaginationConstants;
import com.forum.constant.ThreadSortFields;
import com.forum.dto.request.ThreadCreateRequest;
import com.forum.dto.request.ThreadUpdateRequest;
import com.forum.dto.response.ApiResponse;
import com.forum.dto.response.ThreadResponse;
import com.forum.security.SecurityUtils;
import com.forum.service.ThreadService;
import com.forum.util.MessageUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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
public class ThreadController {
    private final ThreadService threadService;
    private final MessageUtil messageUtil;

    @GetMapping
    public ResponseEntity<ApiResponse> getThreads(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size,
        @RequestParam(defaultValue = "createdAt") String sortBy,
        @RequestParam(defaultValue = "DESC") String sortDir
    ) {
        log.info("Fetching threads: page={}, size={}, sortBy={}, sortDir={}", page, size, sortBy, sortDir);

        int pageSize = Math.min(size, PaginationConstants.MAX_PAGE_SIZE);
        Sort.Direction direction = ThreadSortFields.resolveDirection(sortDir);
        String safeSortBy = ThreadSortFields.resolve(sortBy);
        Pageable pageable = PageRequest.of(page, pageSize, Sort.by(direction, safeSortBy));

        Long userId = SecurityUtils.getCurrentUserId();
        Page<ThreadResponse> threads = threadService.getThreads(pageable, userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.fetch.success", null),
            threads
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse> getThreadById(@PathVariable Long id) {
        log.info("Fetching thread by id: {}", id);

        Long userId = SecurityUtils.getCurrentUserId();
        ThreadResponse thread = threadService.getThreadById(id, userId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.fetch.success", null),
            thread
        ));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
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
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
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
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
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
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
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

        int pageSize = Math.min(size, PaginationConstants.MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(page, pageSize);
        Long userId = SecurityUtils.getCurrentUserId();
        Page<ThreadResponse> threads = threadService.searchThreads(q, pageable, userId);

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

        int pageSize = Math.min(size, PaginationConstants.MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(page, pageSize);
        Long callerUserId = SecurityUtils.getCurrentUserId();
        Page<ThreadResponse> threads = threadService.getUserThreads(userId, pageable, callerUserId);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.fetch.success", null),
            threads
        ));
    }
}
