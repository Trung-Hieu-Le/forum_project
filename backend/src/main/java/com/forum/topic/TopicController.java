package com.forum.topic;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.web.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/topics")
@RequiredArgsConstructor
@Slf4j
class TopicController {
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
}
