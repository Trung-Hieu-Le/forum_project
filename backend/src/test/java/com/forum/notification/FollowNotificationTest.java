package com.forum.notification;

import com.forum.comment.Comment;
import com.forum.comment.CommentRepository;
import com.forum.support.IntegrationTestBase;
import com.forum.thread.ForumThread;
import com.forum.thread.ThreadFollowRepository;
import com.forum.thread.ThreadRepository;
import com.forum.thread.ThreadStatus;
import com.forum.thread.Visibility;
import com.forum.topic.Topic;
import com.forum.topic.TopicRepository;
import com.forum.user.User;
import com.forum.user.UserFollowRepository;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Follow notifications: who gets one, once, and nothing that leaks a private thread. */
class FollowNotificationTest extends IntegrationTestBase {

    @Autowired NotificationService notificationService;
    @Autowired NotificationRepository notificationRepository;
    @Autowired UserRepository userRepository;
    @Autowired TopicRepository topicRepository;
    @Autowired ThreadRepository threadRepository;
    @Autowired CommentRepository commentRepository;
    @Autowired ThreadFollowRepository threadFollows;
    @Autowired UserFollowRepository userFollows;

    private User user(String name, UserRole role) {
        User user = new User(name, name + "@example.com", "x", role);
        user.setFullname("Follow User");
        return userRepository.save(user);
    }

    private ForumThread thread(User owner, Visibility visibility) {
        Topic topic = new Topic();
        topic.setName("Follow topic " + owner.getUsername() + visibility);
        topic.setThreadCount(0);
        topic.setCommentCount(0);
        topic = topicRepository.save(topic);
        ForumThread thread = new ForumThread();
        thread.setTitle("Follow thread");
        thread.setBody("<p>follow body text</p>");
        thread.setCreatedBy(owner);
        thread.setTopic(topic);
        thread.setVisibility(visibility);
        thread.setStatus(ThreadStatus.ACTIVE);
        thread.setCommentCount(0L);
        thread.setViewCount(0L);
        return threadRepository.save(thread);
    }

    private Comment comment(ForumThread thread, User author, Comment parent) {
        Comment c = new Comment();
        c.setBody("<p>hello</p>");
        c.setThread(thread);
        c.setCreatedBy(author);
        c.setParentComment(parent);
        return commentRepository.save(c);
    }

    private List<Notification> sentTo(User recipient) {
        return notificationRepository.findAll().stream()
            .filter(n -> n.getRecipient().getId().equals(recipient.getId())).toList();
    }

    @Test
    void commentNotifiesFollowersOnceAndNeverTheActorOrADuplicate() {
        User owner = user("fn_owner", UserRole.USER);
        User follower = user("fn_follower", UserRole.USER);
        User ownerFollowsToo = user("fn_both", UserRole.USER);
        User commenter = user("fn_commenter", UserRole.USER);
        ForumThread thread = thread(owner, Visibility.PUBLIC);
        threadFollows.follow(follower.getId(), thread.getId());
        threadFollows.follow(commenter.getId(), thread.getId()); // the actor follows too: no self-notice
        threadFollows.follow(owner.getId(), thread.getId());     // already notified as owner: no second one

        notificationService.notifyForNewComment(comment(thread, commenter, null).getId());

        assertThat(sentTo(follower)).extracting(Notification::getKind).containsExactly(NotificationKind.FOLLOWED_THREAD_COMMENT);
        assertThat(sentTo(owner)).extracting(Notification::getKind).containsExactly(NotificationKind.THREAD_COMMENT);
        assertThat(sentTo(commenter)).isEmpty();
        assertThat(sentTo(ownerFollowsToo)).isEmpty();
    }

    @Test
    void privateThreadNotifiesOnlyStaffFollowers() {
        User owner = user("fp_owner", UserRole.USER);
        User plain = user("fp_plain", UserRole.USER);
        User mod = user("fp_mod", UserRole.MODERATOR);
        User commenter = user("fp_commenter", UserRole.USER);
        ForumThread thread = thread(owner, Visibility.PRIVATE);
        threadFollows.follow(plain.getId(), thread.getId());
        threadFollows.follow(mod.getId(), thread.getId());

        notificationService.notifyForNewComment(comment(thread, commenter, null).getId());

        assertThat(sentTo(plain)).isEmpty();
        assertThat(sentTo(mod)).hasSize(1);
    }

    @Test
    void disabledFollowersAreSkipped() {
        User owner = user("fd_owner", UserRole.USER);
        User disabled = user("fd_disabled", UserRole.USER);
        disabled.setEnabled(false);
        userRepository.save(disabled);
        User commenter = user("fd_commenter", UserRole.USER);
        ForumThread thread = thread(owner, Visibility.PUBLIC);
        threadFollows.follow(disabled.getId(), thread.getId());

        notificationService.notifyForNewComment(comment(thread, commenter, null).getId());

        assertThat(sentTo(disabled)).isEmpty();
    }

    @Test
    void newPublicThreadNotifiesTheAuthorsFollowersButAPrivateOneDoesNot() {
        User author = user("fu_author", UserRole.USER);
        User follower = user("fu_follower", UserRole.USER);
        userFollows.follow(follower.getId(), author.getId());

        notificationService.notifyForNewThread(thread(author, Visibility.PRIVATE).getId());
        assertThat(sentTo(follower)).isEmpty();

        ForumThread publicThread = thread(author, Visibility.PUBLIC);
        notificationService.notifyForNewThread(publicThread.getId());
        assertThat(sentTo(follower)).hasSize(1);
        Notification n = sentTo(follower).getFirst();
        assertThat(n.getKind()).isEqualTo(NotificationKind.FOLLOWED_USER_POST);
        assertThat(n.getActor().getId()).isEqualTo(author.getId());
        assertThat(n.getThreadId()).isEqualTo(publicThread.getId());
    }

    @Test
    void anUnreadNotificationFromTheSameActorAboutTheSameThreadIsNotRepeated() {
        User owner = user("nd_owner", UserRole.USER);
        User commenter = user("nd_commenter", UserRole.USER);
        ForumThread thread = thread(owner, Visibility.PUBLIC);

        notificationService.notifyForNewComment(comment(thread, commenter, null).getId());
        notificationService.notifyForNewComment(comment(thread, commenter, null).getId());
        notificationService.notifyForNewComment(comment(thread, commenter, null).getId());
        assertThat(sentTo(owner)).hasSize(1);

        Notification first = sentTo(owner).getFirst();
        first.setRead(true);
        notificationRepository.save(first);
        notificationService.notifyForNewComment(comment(thread, commenter, null).getId());
        assertThat(sentTo(owner)).hasSize(2);
    }

    @Test
    void redeliveringTheSameCommentEventCreatesNoSecondNotification() {
        User owner = user("nr_owner", UserRole.USER);
        User commenter = user("nr_commenter", UserRole.USER);
        Comment c = comment(thread(owner, Visibility.PUBLIC), commenter, null);

        notificationService.notifyForNewComment(c.getId());
        Notification n = sentTo(owner).getFirst();
        n.setRead(true); // even once read, a redelivery must not notify again
        notificationRepository.save(n);
        notificationService.notifyForNewComment(c.getId());

        assertThat(sentTo(owner)).hasSize(1);
    }

    @Test
    void replyOnAThreadThatBecamePrivateDoesNotNotifyAnOutsider() {
        User owner = user("np_owner", UserRole.USER);
        User outsider = user("np_outsider", UserRole.USER);
        User replier = user("np_replier", UserRole.USER);
        ForumThread thread = thread(owner, Visibility.PRIVATE);
        Comment parent = comment(thread, outsider, null);

        notificationService.notifyForNewComment(comment(thread, replier, parent).getId());

        assertThat(sentTo(outsider)).isEmpty();
    }
}
