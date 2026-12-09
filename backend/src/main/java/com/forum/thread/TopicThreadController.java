package com.forum.thread;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.security.SecurityUtils;
import com.forum.shared.web.ApiResponse;
import com.forum.shared.web.PageableFactory;
import com.forum.shared.web.PaginationConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Threads of one topic. Lives in {@code thread} so that {@code topic} does not depend on it. */
@RestController
@RequestMapping("/api/topics/{topicId}/threads")
@RequiredArgsConstructor
@Slf4j
class TopicThreadController {
    private final ThreadQueryService threadQueryService;
    private final MessageUtil messageUtil;

    @GetMapping
    public ResponseEntity<ApiResponse> getTopicThreads(
        @PathVariable Long topicId,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        log.info("Fetching threads by topic: topicId={}, page={}, size={}", topicId, page, size);

        Pageable pageable = PageableFactory.of(page, size);
        Page<ThreadResponse> threads = threadQueryService.getThreadsByTopic(topicId, pageable, SecurityUtils.getCurrentUserId());

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.fetch.success", null),
            threads
        ));
    }
}
