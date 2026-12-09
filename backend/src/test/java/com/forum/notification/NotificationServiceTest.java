package com.forum.notification;

import com.forum.comment.Comment;
import com.forum.shared.i18n.MessageUtil;
import com.forum.thread.ForumThread;
import com.forum.thread.ThreadFollowRepository;
import com.forum.thread.ThreadRepository;
import com.forum.user.User;
import com.forum.user.UserFollowRepository;
import com.forum.user.UserRepository;
import org.springframework.data.domain.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.lenient;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationMapper notificationMapper;

    @Mock
    private MessageUtil messageUtil;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @Mock
    private CacheManager cacheManager;

    @Mock
    private ThreadFollowRepository threadFollowRepository;

    @Mock
    private UserFollowRepository userFollowRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ThreadRepository threadRepository;

    @InjectMocks
    private NotificationService notificationService;

    private User threadOwner;
    private User commenter;
    private User parentAuthor;
    private ForumThread thread;

    @BeforeEach
    void setUp() {
        threadOwner = user(1L, "owner");
        commenter = user(2L, "commenter");
        parentAuthor = user(3L, "parentAuthor");

        thread = new ForumThread();
        thread.setId(10L);
        thread.setTitle("Hello thread");
        thread.setCreatedBy(threadOwner);
        lenient().when(threadFollowRepository.findNotifiableFollowerIds(any(), anyBoolean(), any()))
            .thenReturn(new org.springframework.data.domain.SliceImpl<>(java.util.List.of()));
    }

    @Test
    void topLevelComment_notifiesThreadOwnerOnly() {
        Comment comment = topLevelComment(100L, commenter);
        stubSaveAndMap(200L, NotificationKind.THREAD_COMMENT);
        when(messageUtil.getMessage(eq("notification.threadComment"), any()))
            .thenReturn("commenter commented on your thread");

        notificationService.notifyForNewComment(comment);

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, times(1)).save(saved.capture());
        assertThat(saved.getValue().getKind()).isEqualTo(NotificationKind.THREAD_COMMENT);
        assertThat(saved.getValue().getRecipient().getId()).isEqualTo(threadOwner.getId());
        verify(messagingTemplate).convertAndSendToUser(
            eq("owner"),
            eq("/queue/notifications"),
            any(NotificationResponse.class)
        );
    }

    @Test
    void nestedReply_notifiesParentAuthor_notThreadOwner() {
        Comment parent = topLevelComment(50L, parentAuthor);
        Comment reply = replyComment(101L, commenter, parent);
        stubSaveAndMap(201L, NotificationKind.COMMENT_REPLY);
        when(messageUtil.getMessage(eq("notification.commentReply"), any()))
            .thenReturn("commenter replied to your comment");

        notificationService.notifyForNewComment(reply);

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, times(1)).save(saved.capture());
        assertThat(saved.getValue().getKind()).isEqualTo(NotificationKind.COMMENT_REPLY);
        assertThat(saved.getValue().getRecipient().getId()).isEqualTo(parentAuthor.getId());
        verify(messagingTemplate).convertAndSendToUser(
            eq("parentAuthor"),
            eq("/queue/notifications"),
            any(NotificationResponse.class)
        );
        verify(messageUtil, never()).getMessage(eq("notification.threadComment"), any());
    }

    @Test
    void topLevelCommentOnOwnThread_doesNotNotify() {
        Comment comment = topLevelComment(102L, threadOwner);

        notificationService.notifyForNewComment(comment);

        verify(notificationRepository, never()).save(any());
        verify(messagingTemplate, never()).convertAndSendToUser(any(), any(), any());
    }

    @Test
    void replyToOwnComment_doesNotNotify() {
        Comment parent = topLevelComment(50L, commenter);
        Comment reply = replyComment(103L, commenter, parent);

        notificationService.notifyForNewComment(reply);

        verify(notificationRepository, never()).save(any());
        verify(messagingTemplate, never()).convertAndSendToUser(any(), any(), any());
    }

    @Test
    void replyWhenParentAuthorIsThreadOwner_sendsOnlyCommentReply() {
        Comment parent = topLevelComment(50L, threadOwner);
        Comment reply = replyComment(104L, commenter, parent);
        stubSaveAndMap(202L, NotificationKind.COMMENT_REPLY);
        when(messageUtil.getMessage(eq("notification.commentReply"), any()))
            .thenReturn("commenter replied to your comment");

        notificationService.notifyForNewComment(reply);

        verify(notificationRepository, times(1)).save(any());
        verify(messageUtil, never()).getMessage(eq("notification.threadComment"), any());
        verify(messagingTemplate).convertAndSendToUser(
            eq("owner"),
            eq("/queue/notifications"),
            any(NotificationResponse.class)
        );
    }

    private void stubSaveAndMap(Long notificationId, NotificationKind kind) {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> {
            Notification notification = invocation.getArgument(0);
            notification.setId(notificationId);
            return notification;
        });
        when(notificationMapper.toResponse(any(Notification.class))).thenAnswer(invocation -> {
            Notification notification = invocation.getArgument(0);
            return NotificationResponse.builder()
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
