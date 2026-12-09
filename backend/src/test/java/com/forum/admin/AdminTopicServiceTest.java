package com.forum.admin;

import com.forum.moderation.ModerationLogService;
import com.forum.shared.error.ValidationException;
import com.forum.shared.error.DuplicateResourceException;
import com.forum.thread.ThreadRepository;
import com.forum.topic.TopicCreateRequest;
import com.forum.topic.Topic;
import com.forum.topic.TopicRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminTopicServiceTest {

    @Mock TopicRepository topicRepository;
    @Mock ThreadRepository threadRepository;
    @Mock ModerationLogService moderationLogService;

    AdminTopicService service;

    @BeforeEach
    void setUp() {
        service = new AdminTopicService(topicRepository, threadRepository, moderationLogService);
    }

    private Topic topicWithCounters(long id, int threadCount) {
        Topic topic = new Topic();
        topic.setId(id);
        topic.setName("Topic " + id);
        topic.setThreadCount(threadCount);
        topic.setCommentCount(0);
        return topic;
    }

    @Test
    void deleteIsRefusedWhileAnyThreadRowReferencesTheTopicEvenIfCounterIsZero() {
        // Soft-deleted threads decrement the counter but keep the FK, so the counter alone is not safe.
        when(topicRepository.findById(5L)).thenReturn(Optional.of(topicWithCounters(5L, 0)));
        when(threadRepository.existsByTopicId(5L)).thenReturn(true);

        assertThatThrownBy(() -> service.deleteTopic(5L, 1L))
            .isInstanceOf(ValidationException.class)
            .hasMessage("admin.topic.delete.hasThreads");
        verify(topicRepository, never()).delete(any());
    }

    @Test
    void deletesEmptyTopic() {
        Topic topic = topicWithCounters(6L, 0);
        when(topicRepository.findById(6L)).thenReturn(Optional.of(topic));
        when(threadRepository.existsByTopicId(6L)).thenReturn(false);

        service.deleteTopic(6L, 1L);

        verify(topicRepository).delete(topic);
    }

    @Test
    void createTopicChecksDuplicatesWithTheTrimmedName() {
        when(topicRepository.findByName("General")).thenReturn(Optional.of(topicWithCounters(1L, 0)));

        assertThatThrownBy(() -> service.createTopic(new TopicCreateRequest("  General ", null, null), 1L))
            .isInstanceOf(DuplicateResourceException.class)
            .hasMessage("topic.name.exists");
        verify(topicRepository, never()).save(any());
    }
}
