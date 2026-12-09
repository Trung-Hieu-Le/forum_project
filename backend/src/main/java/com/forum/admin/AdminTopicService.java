package com.forum.admin;

import com.forum.moderation.ModerationAction;
import com.forum.moderation.ModerationLogService;
import com.forum.moderation.ModerationTargetType;
import com.forum.shared.error.DuplicateResourceException;
import com.forum.shared.error.ResourceNotFoundException;
import com.forum.shared.error.ValidationException;
import com.forum.thread.ThreadRepository;
import com.forum.topic.Topic;
import com.forum.topic.TopicCreateRequest;
import com.forum.topic.TopicRepository;
import com.forum.topic.TopicResponse;
import com.forum.topic.TopicUpdateRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
class AdminTopicService {

    private final TopicRepository topicRepository;
    private final ThreadRepository threadRepository;
    private final ModerationLogService moderationLogService;

    @CacheEvict(value = "topicsList", allEntries = true)
    public TopicResponse createTopic(TopicCreateRequest request, Long actorId) {
        String name = request.name().trim();
        if (topicRepository.findByName(name).isPresent()) {
            throw new DuplicateResourceException("topic.name.exists");
        }

        Topic topic = new Topic();
        topic.setName(name);
        topic.setDescription(request.description());
        topic.setIcon(request.icon());
        topic.setThreadCount(0);
        topic.setCommentCount(0);
        Topic saved = topicRepository.save(topic);

        moderationLogService.log(
            actorId,
            ModerationAction.CREATE_TOPIC,
            ModerationTargetType.TOPIC,
            saved.getId(),
            saved.getName()
        );

        return toResponse(saved);
    }

    @CacheEvict(value = "topicsList", allEntries = true)
    public TopicResponse updateTopic(Long id, TopicUpdateRequest request, Long actorId) {
        Topic topic = topicRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Topic not found"));

        topicRepository.findByName(request.name().trim())
            .filter(existing -> !existing.getId().equals(id))
            .ifPresent(existing -> {
                throw new DuplicateResourceException("topic.name.exists");
            });

        topic.setName(request.name().trim());
        topic.setDescription(request.description());
        topic.setIcon(request.icon());
        Topic saved = topicRepository.save(topic);

        moderationLogService.log(
            actorId,
            ModerationAction.UPDATE_TOPIC,
            ModerationTargetType.TOPIC,
            id,
            saved.getName()
        );

        return toResponse(saved);
    }

    @CacheEvict(value = "topicsList", allEntries = true)
    public void deleteTopic(Long id, Long actorId) {
        Topic topic = topicRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Topic not found"));

        // Soft-deleted threads still reference the topic (FK), so check rows, not the denormalised counter.
        if (threadRepository.existsByTopicId(id)) {
            throw new ValidationException("admin.topic.delete.hasThreads");
        }

        moderationLogService.log(
            actorId,
            ModerationAction.DELETE_TOPIC,
            ModerationTargetType.TOPIC,
            id,
            topic.getName()
        );

        topicRepository.delete(topic);
        log.info("Topic deleted: id={}", id);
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
