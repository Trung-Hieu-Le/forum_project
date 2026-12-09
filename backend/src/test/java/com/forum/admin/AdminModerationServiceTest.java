package com.forum.admin;

import com.forum.comment.CommentService;
import com.forum.moderation.ModerationLogMapper;
import com.forum.moderation.ModerationLogRepository;
import com.forum.moderation.ModerationLogService;
import com.forum.shared.error.ResourceNotFoundException;
import com.forum.shared.event.EventPublisher;
import com.forum.thread.ForumThread;
import com.forum.thread.ThreadMapper;
import com.forum.thread.ThreadPolicy;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadService;
import com.forum.thread.ThreadStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class AdminModerationServiceTest {

    @Mock ThreadRepository threadRepository;
    @Mock ThreadMapper threadMapper;
    @Mock ThreadService threadService;
    @Mock ThreadPolicy threadPolicy;
    @Mock CommentService commentService;
    @Mock ModerationLogService moderationLogService;
    @Mock ModerationLogRepository moderationLogRepository;
    @Mock ModerationLogMapper moderationLogMapper;
    @Mock EventPublisher eventPublisher;

    @Test
    void deletedThreadCannotBeBroughtBackThroughStatusChange() {
        ForumThread thread = new ForumThread();
        thread.setStatus(ThreadStatus.DELETED);
        when(threadRepository.findByIdWithDetails(5L)).thenReturn(Optional.of(thread));
        var service = new AdminModerationService(threadRepository, threadMapper, threadService, threadPolicy, commentService,
            moderationLogService, moderationLogRepository, moderationLogMapper, eventPublisher);

        assertThatThrownBy(() -> service.updateThreadStatus(5L, new AdminUpdateThreadStatusRequest(ThreadStatus.ACTIVE), 1L))
            .isInstanceOf(ResourceNotFoundException.class);
        verify(threadRepository, never()).save(any());
    }
}
