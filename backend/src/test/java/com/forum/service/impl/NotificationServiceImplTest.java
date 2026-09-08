package com.forum.service.impl;

import com.forum.dto.response.InboxNotificationResponse;
import com.forum.entity.Comment;
import com.forum.entity.InboxNotification;
import com.forum.entity.Thread;
import com.forum.entity.User;
import com.forum.enums.InboxNotificationKind;
import com.forum.repository.InboxNotificationRepository;
import com.forum.service.mapper.InboxNotificationMapper;
import com.forum.util.MessageUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    @Mock
    private InboxNotificationRepository inboxNotificationRepository;

    @Mock
    private InboxNotificationMapper inboxNotificationMapper;

    @Mock
    private MessageUtil messageUtil;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private NotificationServiceImpl notificationService;

    private User threadOwner;
    private User commenter;
    private User parentAuthor;
    private Thread thread;

    @BeforeEach
    void setUp() {
        threadOwner = user(1L, "owner");
        commenter = user(2L, "commenter");
        parentAuthor = user(3L, "parentAuthor");

        thread = new Thread();
        thread.setId(10L);
        thread.setTitle("Hello thread");
        thread.setCreatedBy(threadOwner);
    }

    @Test
    void topLevelComment_notifiesThreadOwnerOnly() {
        Comment comment = topLevelComment(100L, commenter);
        stubSaveAndMap(200L, InboxNotificationKind.THREAD_COMMENT);
        when(messageUtil.getMessage(eq("notification.threadComment"), any()))
            .thenReturn("commenter commented on your thread");

        notificationService.notifyForNewComment(comment);

        ArgumentCaptor<InboxNotification> saved = ArgumentCaptor.forClass(InboxNotification.class);
        verify(inboxNotificationRepository, times(1)).save(saved.capture());
        assertThat(saved.getValue().getKind()).isEqualTo(InboxNotificationKind.THREAD_COMMENT);
        assertThat(saved.getValue().getRecipient().getId()).isEqualTo(threadOwner.getId());
        verify(messagingTemplate).convertAndSendToUser(
            eq("owner"),
            eq("/queue/notifications"),
            any(InboxNotificationResponse.class)
        );
    }

    @Test
    void nestedReply_notifiesParentAuthor_notThreadOwner() {
        Comment parent = topLevelComment(50L, parentAuthor);
        Comment reply = replyComment(101L, commenter, parent);
        stubSaveAndMap(201L, InboxNotificationKind.COMMENT_REPLY);
        when(messageUtil.getMessage(eq("notification.commentReply"), any()))
            .thenReturn("commenter replied to your comment");

        notificationService.notifyForNewComment(reply);

        ArgumentCaptor<InboxNotification> saved = ArgumentCaptor.forClass(InboxNotification.class);
        verify(inboxNotificationRepository, times(1)).save(saved.capture());
        assertThat(saved.getValue().getKind()).isEqualTo(InboxNotificationKind.COMMENT_REPLY);
        assertThat(saved.getValue().getRecipient().getId()).isEqualTo(parentAuthor.getId());
        verify(messagingTemplate).convertAndSendToUser(
            eq("parentAuthor"),
            eq("/queue/notifications"),
            any(InboxNotificationResponse.class)
        );
        verify(messageUtil, never()).getMessage(eq("notification.threadComment"), any());
    }

    @Test
    void topLevelCommentOnOwnThread_doesNotNotify() {
        Comment comment = topLevelComment(102L, threadOwner);

        notificationService.notifyForNewComment(comment);

        verify(inboxNotificationRepository, never()).save(any());
        verify(messagingTemplate, never()).convertAndSendToUser(any(), any(), any());
    }

    @Test
    void replyToOwnComment_doesNotNotify() {
        Comment parent = topLevelComment(50L, commenter);
        Comment reply = replyComment(103L, commenter, parent);

        notificationService.notifyForNewComment(reply);

        verify(inboxNotificationRepository, never()).save(any());
        verify(messagingTemplate, never()).convertAndSendToUser(any(), any(), any());
    }

    @Test
    void replyWhenParentAuthorIsThreadOwner_sendsOnlyCommentReply() {
        Comment parent = topLevelComment(50L, threadOwner);
        Comment reply = replyComment(104L, commenter, parent);
        stubSaveAndMap(202L, InboxNotificationKind.COMMENT_REPLY);
        when(messageUtil.getMessage(eq("notification.commentReply"), any()))
            .thenReturn("commenter replied to your comment");

        notificationService.notifyForNewComment(reply);

        verify(inboxNotificationRepository, times(1)).save(any());
        verify(messageUtil, never()).getMessage(eq("notification.threadComment"), any());
        verify(messagingTemplate).convertAndSendToUser(
            eq("owner"),
            eq("/queue/notifications"),
            any(InboxNotificationResponse.class)
        );
    }

    private void stubSaveAndMap(Long notificationId, InboxNotificationKind kind) {
        when(inboxNotificationRepository.save(any(InboxNotification.class))).thenAnswer(invocation -> {
            InboxNotification notification = invocation.getArgument(0);
            notification.setId(notificationId);
            return notification;
        });
        when(inboxNotificationMapper.toResponse(any(InboxNotification.class))).thenAnswer(invocation -> {
            InboxNotification notification = invocation.getArgument(0);
            return InboxNotificationResponse.builder()
                .id(notification.getId())
                .kind(kind)
                .message(notification.getMessage())
                .threadId(notification.getThreadId())
                .threadTitle(notification.getThreadTitle())
                .commentId(notification.getCommentId())
                .read(false)
                .build();
        });
    }

    private Comment topLevelComment(Long id, User author) {
        Comment comment = new Comment();
        comment.setId(id);
        comment.setCreatedBy(author);
        comment.setThread(thread);
        comment.setParentComment(null);
        return comment;
    }

    private Comment replyComment(Long id, User author, Comment parent) {
        Comment comment = topLevelComment(id, author);
        comment.setParentComment(parent);
        return comment;
    }

    private static User user(Long id, String username) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setFullname(username);
        user.setEmail(username + "@example.com");
        user.setPassword("secret");
        return user;
    }
}
