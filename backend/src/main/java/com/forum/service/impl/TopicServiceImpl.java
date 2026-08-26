package com.forum.service.impl;

import com.forum.dto.response.TopicResponse;
import com.forum.dto.response.ThreadResponse;
import com.forum.entity.Topic;
import com.forum.exception.ResourceNotFoundException;
import com.forum.repository.TopicRepository;
import com.forum.security.SecurityUtils;
import com.forum.service.ThreadService;
import com.forum.service.TopicService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class TopicServiceImpl implements TopicService {
    private final TopicRepository topicRepository;
    private final ThreadService threadService;

    @Override
    @Transactional(readOnly = true)
    public List<TopicResponse> getAllTopics() {
        log.debug("Fetching all topics");

        return topicRepository.findAllByOrderByNameAsc().stream()
            .map(this::toResponse)
            .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public TopicResponse getTopicById(Long id) {
        log.debug("Fetching topic by id: {}", id);

        Topic topic = topicRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Topic not found"));

        return toResponse(topic);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ThreadResponse> getTopicThreads(Long topicId, Pageable pageable) {
        log.debug("Fetching threads by topic: topicId={}", topicId);
        Long userId = SecurityUtils.getCurrentUserId();
        return threadService.getThreadsByTopic(topicId, pageable, userId);
    }

    private TopicResponse toResponse(Topic topic) {
        return TopicResponse.builder()
            .id(topic.getId())
            .name(topic.getName())
            .description(topic.getDescription())
            .icon(topic.getIcon())
            .threadCount(topic.getThreadCount())
            .commentCount(topic.getCommentCount())
            .build();
    }
}
