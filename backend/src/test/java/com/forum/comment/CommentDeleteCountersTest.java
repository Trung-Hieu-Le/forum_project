package com.forum.comment;

import com.forum.shared.event.EventPublisher;
import com.forum.thread.ForumThread;
import com.forum.thread.ThreadDetailCache;
import com.forum.thread.ThreadPolicy;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadStatus;
import com.forum.topic.Topic;
import com.forum.topic.TopicRepository;
import com.forum.user.User;
import com.forum.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommentDeleteCountersTest {

    @Mock CommentRepository commentRepository;
    @Mock ThreadRepository threadRepository;
    @Mock TopicRepository topicRepository;
    @Mock UserRepository userRepository;
    @Mock CommentMapper commentMapper;
    @Mock ThreadPolicy threadPolicy;
    @Mock EventPublisher eventPublisher;
    @Mock ThreadDetailCache threadDetailCache;

    private Comment commentOn(ThreadStatus status) {
        Topic topic = new Topic();
        topic.setId(3L);
        ForumThread thread = new ForumThread();
        thread.setId(10L);
        thread.setStatus(status);
        thread.setTopic(topic);
        Comment comment = new Comment();
        comment.setThread(thread);
        comment.setCreatedBy(new User());
        comment.setDeleted(false);
        when(commentRepository.findById(7L)).thenReturn(Optional.of(comment));
        return comment;
    }

    private CommentService service() {
        return new CommentService(commentRepository, threadRepository, topicRepository, userRepository,
            commentMapper, threadPolicy, eventPublisher, threadDetailCache);
    }

    @Test
    void deletingACommentOfADeletedThreadDoesNotSubtractFromTheTopicAgain() {
        // Deleting the thread already subtracted its live comments from the topic.
        commentOn(ThreadStatus.DELETED);

        service().deleteComment(7L, 1L);

        verify(topicRepository, never()).decrementCommentCount(any());
        verify(threadRepository, never()).decrementCommentCount(any());
    }

    @Test
    void deletingACommentOfALiveThreadSubtractsFromThreadAndTopic() {
        commentOn(ThreadStatus.ACTIVE);

        service().deleteComment(7L, 1L);

        verify(topicRepository).decrementCommentCount(3L);
        verify(threadRepository).decrementCommentCount(10L);
    }
}
