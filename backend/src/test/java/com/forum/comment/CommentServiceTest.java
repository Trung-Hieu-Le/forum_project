package com.forum.comment;

import com.forum.shared.error.ForbiddenException;
import com.forum.shared.event.EventPublisher;
import com.forum.thread.ThreadDetailCache;
import com.forum.thread.ForumThread;
import com.forum.thread.ThreadPolicy;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadStatus;
import com.forum.topic.TopicRepository;
import com.forum.user.User;
import com.forum.user.UserRepository;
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
class CommentServiceTest {

    private static final long THREAD_ID = 10L;
    private static final long MEMBER = 1L;

    @Mock CommentRepository commentRepository;
    @Mock ThreadRepository threadRepository;
    @Mock TopicRepository topicRepository;
    @Mock UserRepository userRepository;
    @Mock CommentMapper commentMapper;
    @Mock ThreadPolicy threadPolicy;
    @Mock EventPublisher eventPublisher;
    @Mock ThreadDetailCache threadDetailCache;

    CommentService service;
    ForumThread lockedThread;

    @BeforeEach
    void setUp() {
        service = new CommentService(commentRepository, threadRepository, topicRepository, userRepository,
            commentMapper, threadPolicy, eventPublisher, threadDetailCache);
        lockedThread = new ForumThread();
        lockedThread.setId(THREAD_ID);
        lockedThread.setStatus(ThreadStatus.LOCKED);
        when(threadPolicy.requireReadableThread(THREAD_ID, MEMBER)).thenReturn(lockedThread);
        org.mockito.Mockito.doThrow(new ForbiddenException("thread.locked"))
            .when(threadPolicy).requireWritableThread(lockedThread, MEMBER);
    }

    @Test
    void createCommentOnLockedThreadIsRejected() {
        var request = new CommentCreateRequest("<p>hello there</p>", null);

        assertThatThrownBy(() -> service.createComment(THREAD_ID, request, MEMBER))
            .isInstanceOf(ForbiddenException.class)
            .hasMessage("thread.locked");
        verify(commentRepository, never()).save(any());
    }

    @Test
    void updateCommentOnLockedThreadIsRejected() {
        Comment comment = new Comment();
        comment.setId(5L);
        comment.setThread(lockedThread);
        comment.setDeleted(false);
        comment.setCreatedBy(new User());
        when(commentRepository.findById(5L)).thenReturn(Optional.of(comment));

        assertThatThrownBy(() -> service.updateComment(5L, "<p>edited</p>", MEMBER))
            .isInstanceOf(ForbiddenException.class)
            .hasMessage("thread.locked");
        verify(commentRepository, never()).save(any());
    }
}
