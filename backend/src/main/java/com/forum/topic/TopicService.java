package com.forum.topic;

import com.forum.shared.error.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
class TopicService {
    private final TopicRepository topicRepository;

    @Transactional(readOnly = true)
    @Cacheable(value = "topicsList")
    public List<TopicResponse> getAllTopics() {
        log.debug("Fetching all topics");

        return topicRepository.findAllByOrderByNameAsc().stream()
            .map(this::toResponse)
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public TopicResponse getTopicById(Long id) {
        log.debug("Fetching topic by id: {}", id);

        Topic topic = topicRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Topic not found"));

        return toResponse(topic);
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
