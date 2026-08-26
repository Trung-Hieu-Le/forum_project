package com.forum.controller;

import com.forum.constant.PaginationConstants;
import com.forum.dto.response.ApiResponse;
import com.forum.dto.response.TopicResponse;
import com.forum.dto.response.ThreadResponse;
import com.forum.service.TopicService;
import com.forum.util.MessageUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/topics")
@RequiredArgsConstructor
@Slf4j
public class TopicController {
    private final TopicService topicService;
    private final MessageUtil messageUtil;

    @GetMapping
    public ResponseEntity<ApiResponse> getAllTopics() {
        log.info("Fetching all topics");

        List<TopicResponse> topics = topicService.getAllTopics();

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("topic.fetch.success", null),
            topics
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse> getTopicById(@PathVariable Long id) {
        log.info("Fetching topic by id: {}", id);

        TopicResponse topic = topicService.getTopicById(id);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("topic.fetch.success", null),
            topic
        ));
    }

    @GetMapping("/{id}/threads")
    public ResponseEntity<ApiResponse> getTopicThreads(
        @PathVariable Long id,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "" + PaginationConstants.DEFAULT_PAGE_SIZE) int size
    ) {
        log.info("Fetching threads by topic: topicId={}, page={}, size={}", id, page, size);

        int pageSize = Math.min(size, PaginationConstants.MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(page, pageSize);
        Page<ThreadResponse> threads = topicService.getTopicThreads(id, pageable);

        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("thread.fetch.success", null),
            threads
        ));
    }
}
