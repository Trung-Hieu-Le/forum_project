package com.forum.admin;

import com.forum.shared.i18n.MessageUtil;
import com.forum.shared.security.SecurityUtils;
import com.forum.shared.web.ApiResponse;
import com.forum.topic.TopicCreateRequest;
import com.forum.topic.TopicResponse;
import com.forum.topic.TopicUpdateRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/topics")
@RequiredArgsConstructor
class AdminTopicController {

    private final AdminTopicService adminTopicService;
    private final MessageUtil messageUtil;

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> createTopic(@Valid @RequestBody TopicCreateRequest request) {
        Long actorId = SecurityUtils.getCurrentUserId();
        TopicResponse topic = adminTopicService.createTopic(request, actorId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
            messageUtil.getMessage("admin.topics.created", null),
            topic
        ));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> updateTopic(
        @PathVariable Long id,
        @Valid @RequestBody TopicUpdateRequest request
    ) {
        Long actorId = SecurityUtils.getCurrentUserId();
        TopicResponse topic = adminTopicService.updateTopic(id, request, actorId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.topics.updated", null),
            topic
        ));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    public ResponseEntity<ApiResponse> deleteTopic(@PathVariable Long id) {
        Long actorId = SecurityUtils.getCurrentUserId();
        adminTopicService.deleteTopic(id, actorId);
        return ResponseEntity.ok(ApiResponse.success(
            messageUtil.getMessage("admin.topics.deleted", null),
            null
        ));
    }
}
