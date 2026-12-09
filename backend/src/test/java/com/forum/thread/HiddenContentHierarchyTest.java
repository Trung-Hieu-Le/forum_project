package com.forum.thread;

import com.forum.comment.Comment;
import com.forum.comment.CommentMapper;
import com.forum.comment.CommentRepository;
import com.forum.comment.CommentService;
import com.forum.shared.error.ForbiddenException;
import com.forum.shared.event.EventPublisher;
import com.forum.topic.Topic;
import com.forum.topic.TopicRepository;
import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.CacheManager;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

/**
 * Who may undo a hide: the author restores their own hide, but a hide by staff needs an equal or higher
 * role (ADMIN outranks MODERATOR). Uses the real {@link ThreadPolicy}; only repositories are mocked.
 */
@ExtendWith(MockitoExtension.class)
class HiddenContentHierarchyTest {

    private static final long AUTHOR = 1L;
    private static final long MODERATOR = 2L;
    private static final long ADMIN = 3L;
    private static final long OTHER_MODERATOR = 4L;

    @Mock ThreadRepository threadRepository;
    @Mock TopicRepository topicRepository;
    @Mock UserRepository userRepository;
    @Mock ThreadMapper threadMapper;
    @Mock EventPublisher eventPublisher;
    @Mock CacheManager cacheManager;
    @Mock ThreadViewCounter viewCounter;
    @Mock CommentRepository commentRepository;
    @Mock CommentMapper commentMapper;
    @Mock ThreadDetailCache threadDetailCache;
    @Mock ThreadSearchIndex searchService;

    ThreadService threads;
    CommentService comments;
    ForumThread thread;
    Comment comment;

    @BeforeEach
    void setUp() {
        ThreadPolicy policy = new ThreadPolicy(threadRepository, userRepository);
        threads = new ThreadService(threadRepository, topicRepository, userRepository, threadMapper, policy,
            eventPublisher);
        comments = new CommentService(commentRepository, threadRepository, topicRepository, userRepository,
            commentMapper, policy, eventPublisher, threadDetailCache);

        user(AUTHOR, UserRole.USER);
        user(MODERATOR, UserRole.MODERATOR);
        user(OTHER_MODERATOR, UserRole.MODERATOR);
        user(ADMIN, UserRole.ADMIN);

        thread = new ForumThread();
        thread.setId(10L);
        thread.setCreatedBy(userRepository.findById(AUTHOR).orElseThrow());
        Topic topic = new Topic();
        topic.setId(1L);
        thread.setTopic(topic);
        thread.setStatus(ThreadStatus.ACTIVE);
        thread.setVisibility(Visibility.PUBLIC);
        lenient().when(threadRepository.findById(10L)).thenReturn(Optional.of(thread));
        lenient().when(threadRepository.findByIdWithDetails(10L)).thenReturn(Optional.of(thread));
        lenient().when(threadRepository.save(any(ForumThread.class))).then(returnsFirstArg());

        comment = new Comment();
        comment.setId(20L);
        comment.setThread(thread);
        comment.setCreatedBy(thread.getCreatedBy());
        comment.setDeleted(false);
        comment.setVisible(true);
        lenient().when(commentRepository.findById(20L)).thenReturn(Optional.of(comment));
        lenient().when(commentRepository.save(any(Comment.class))).then(returnsFirstArg());
    }

    private void user(long id, UserRole role) {
        User user = new User("u" + id, "u" + id + "@example.com", "hash", role);
        user.setId(id);
        lenient().when(userRepository.findById(id)).thenReturn(Optional.of(user));
    }

    private static void assertHiddenByStaff(Runnable action) {
        assertThatThrownBy(action::run)
            .isInstanceOf(ForbiddenException.class)
            .hasMessage("moderation.hiddenByStaff");
    }

    // ---- threads: toggle ----

    @Test
    void authorHidesAndRestoresOwnThread() {
        threads.toggleThreadVisibility(10L, AUTHOR);
        assertThat(thread.getVisibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(thread.getHiddenByRole()).isNull();

        threads.toggleThreadVisibility(10L, AUTHOR);
        assertThat(thread.getVisibility()).isEqualTo(Visibility.PUBLIC);
    }

    @Test
    void authorCannotRestoreThreadHiddenByModerator() {
        threads.toggleThreadVisibility(10L, MODERATOR);
        assertThat(thread.getHiddenByRole()).isEqualTo(UserRole.MODERATOR);

        assertHiddenByStaff(() -> threads.toggleThreadVisibility(10L, AUTHOR));
        assertThat(thread.getVisibility()).isEqualTo(Visibility.PRIVATE);
    }

    @Test
    void moderatorAndAdminCanRestoreThreadHiddenByModerator() {
        threads.toggleThreadVisibility(10L, MODERATOR);
        threads.toggleThreadVisibility(10L, OTHER_MODERATOR);
        assertThat(thread.getVisibility()).isEqualTo(Visibility.PUBLIC);
        assertThat(thread.getHiddenByRole()).isNull();

        threads.toggleThreadVisibility(10L, MODERATOR);
        threads.toggleThreadVisibility(10L, ADMIN);
        assertThat(thread.getVisibility()).isEqualTo(Visibility.PUBLIC);
        assertThat(thread.getHiddenByRole()).isNull();
    }

    @Test
    void onlyAdminCanRestoreThreadHiddenByAdmin() {
        threads.toggleThreadVisibility(10L, ADMIN);
        assertThat(thread.getHiddenByRole()).isEqualTo(UserRole.ADMIN);

        assertHiddenByStaff(() -> threads.toggleThreadVisibility(10L, AUTHOR));
        assertHiddenByStaff(() -> threads.toggleThreadVisibility(10L, MODERATOR));
        assertThat(thread.getVisibility()).isEqualTo(Visibility.PRIVATE);

        threads.toggleThreadVisibility(10L, ADMIN);
        assertThat(thread.getVisibility()).isEqualTo(Visibility.PUBLIC);
        assertThat(thread.getHiddenByRole()).isNull();
    }

    // ---- threads: edit form must not be a back door ----

    @Test
    void authorCannotRestoreStaffHiddenThreadThroughEditForm() {
        threads.toggleThreadVisibility(10L, MODERATOR);

        var edit = new ThreadUpdateRequest("A valid title", "<p>A long enough body text</p>", Visibility.PUBLIC);
        assertHiddenByStaff(() -> threads.updateThread(10L, edit, AUTHOR));
        assertThat(thread.getVisibility()).isEqualTo(Visibility.PRIVATE);
    }

    @Test
    void moderatorHidingThroughEditFormIsRecordedAsStaffHide() {
        var edit = new ThreadUpdateRequest("A valid title", "<p>A long enough body text</p>", Visibility.PRIVATE);
        threads.updateThread(10L, edit, MODERATOR);

        assertThat(thread.getHiddenByRole()).isEqualTo(UserRole.MODERATOR);
        assertHiddenByStaff(() -> threads.toggleThreadVisibility(10L, AUTHOR));
    }

    @Test
    void editWithoutVisibilityChangeKeepsStaffHide() {
        threads.toggleThreadVisibility(10L, ADMIN);

        var edit = new ThreadUpdateRequest("A valid title", "<p>A long enough body text</p>", Visibility.PRIVATE);
        threads.updateThread(10L, edit, AUTHOR);

        assertThat(thread.getVisibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(thread.getHiddenByRole()).isEqualTo(UserRole.ADMIN);
    }

    // ---- comments ----

    @Test
    void authorHidesAndRestoresOwnComment() {
        comments.toggleCommentVisibility(20L, AUTHOR);
        assertThat(comment.getVisible()).isFalse();
        assertThat(comment.getHiddenByRole()).isNull();

        comments.toggleCommentVisibility(20L, AUTHOR);
        assertThat(comment.getVisible()).isTrue();
    }

    @Test
    void authorCannotRestoreCommentHiddenByModerator() {
        comments.toggleCommentVisibility(20L, MODERATOR);
        assertThat(comment.getHiddenByRole()).isEqualTo(UserRole.MODERATOR);

        assertHiddenByStaff(() -> comments.toggleCommentVisibility(20L, AUTHOR));
        assertThat(comment.getVisible()).isFalse();
    }

    @Test
    void adminCanRestoreCommentHiddenByModerator() {
        comments.toggleCommentVisibility(20L, MODERATOR);
        comments.toggleCommentVisibility(20L, ADMIN);

        assertThat(comment.getVisible()).isTrue();
        assertThat(comment.getHiddenByRole()).isNull();
    }

    @Test
    void moderatorCannotRestoreCommentHiddenByAdmin() {
        comments.toggleCommentVisibility(20L, ADMIN);

        assertHiddenByStaff(() -> comments.toggleCommentVisibility(20L, MODERATOR));
        assertHiddenByStaff(() -> comments.toggleCommentVisibility(20L, AUTHOR));
        assertThat(comment.getVisible()).isFalse();

        comments.toggleCommentVisibility(20L, ADMIN);
        assertThat(comment.getVisible()).isTrue();
    }

    @Test
    void staffMayRestoreCommentHiddenByItsAuthor() {
        comments.toggleCommentVisibility(20L, AUTHOR);
        comments.toggleCommentVisibility(20L, MODERATOR);

        assertThat(comment.getVisible()).isTrue();
    }

    // ---- hiding content of a higher role ----

    private void adminOwns() {
        User admin = userRepository.findById(ADMIN).orElseThrow();
        thread.setCreatedBy(admin);
        comment.setCreatedBy(admin);
    }

    private static void assertCannotHideHigher(Runnable action) {
        assertThatThrownBy(action::run)
            .isInstanceOf(ForbiddenException.class)
            .hasMessage("moderation.cannotHideHigherRole");
    }

    @Test
    void moderatorCannotHideAdminThreadOrComment() {
        adminOwns();

        assertCannotHideHigher(() -> threads.toggleThreadVisibility(10L, MODERATOR));
        assertCannotHideHigher(() -> comments.toggleCommentVisibility(20L, MODERATOR));
        assertThat(thread.getVisibility()).isEqualTo(Visibility.PUBLIC);
        assertThat(comment.getVisible()).isTrue();
    }

    @Test
    void moderatorCannotHideAdminThreadThroughEditForm() {
        adminOwns();

        var edit = new ThreadUpdateRequest("A valid title", "<p>A long enough body text</p>", Visibility.PRIVATE);
        assertForbidden(() -> threads.updateThread(10L, edit, MODERATOR), "moderation.cannotEditHigherRole");
        assertThat(thread.getVisibility()).isEqualTo(Visibility.PUBLIC);
    }

    @Test
    void adminHidesOwnAndModeratorContent() {
        adminOwns();
        threads.toggleThreadVisibility(10L, ADMIN);
        assertThat(thread.getHiddenByRole()).isNull();

        thread.setCreatedBy(userRepository.findById(MODERATOR).orElseThrow());
        thread.setVisibility(Visibility.PUBLIC);
        threads.toggleThreadVisibility(10L, ADMIN);
        assertThat(thread.getHiddenByRole()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    void moderatorMayHideAnotherModeratorsContent() {
        thread.setCreatedBy(userRepository.findById(OTHER_MODERATOR).orElseThrow());
        threads.toggleThreadVisibility(10L, MODERATOR);

        assertThat(thread.getVisibility()).isEqualTo(Visibility.PRIVATE);
    }

    @Test
    void strangerCannotHideSomeoneElsesContent() {
        user(99L, UserRole.USER);

        assertThatThrownBy(() -> comments.toggleCommentVisibility(20L, 99L))
            .isInstanceOf(ForbiddenException.class)
            .hasMessage("error.access.denied");
    }

    // ---- deleting content of a higher role ----

    private static void assertCannotDeleteHigher(Runnable action) {
        assertThatThrownBy(action::run)
            .isInstanceOf(ForbiddenException.class)
            .hasMessage("moderation.cannotDeleteHigherRole");
    }

    @Test
    void moderatorCannotDeleteAdminThreadOrComment() {
        adminOwns();

        assertCannotDeleteHigher(() -> threads.deleteThread(10L, MODERATOR));
        assertCannotDeleteHigher(() -> comments.deleteComment(20L, MODERATOR));
        assertThat(thread.getStatus()).isEqualTo(ThreadStatus.ACTIVE);
        assertThat(comment.getDeleted()).isFalse();
    }

    @Test
    void adminDeletesModeratorContentAndModeratorDeletesPeerAndUserContent() {
        threads.deleteThread(10L, MODERATOR);
        assertThat(thread.getStatus()).isEqualTo(ThreadStatus.DELETED);

        thread.setStatus(ThreadStatus.ACTIVE);
        thread.setCreatedBy(userRepository.findById(OTHER_MODERATOR).orElseThrow());
        threads.deleteThread(10L, MODERATOR);
        assertThat(thread.getStatus()).isEqualTo(ThreadStatus.DELETED);

        comment.setCreatedBy(userRepository.findById(MODERATOR).orElseThrow());
        comments.deleteComment(20L, ADMIN);
        assertThat(comment.getDeleted()).isTrue();
    }

    @Test
    void adminCanDeleteOwnContentAndStrangerCannotDeleteAnyone() {
        adminOwns();
        comments.deleteComment(20L, ADMIN);
        assertThat(comment.getDeleted()).isTrue();

        user(99L, UserRole.USER);
        comment.setDeleted(false);
        assertThatThrownBy(() -> comments.deleteComment(20L, 99L))
            .isInstanceOf(ForbiddenException.class)
            .hasMessage("error.access.denied");
    }

    // ---- editing / showing content of a higher role ----

    private static void assertForbidden(Runnable action, String message) {
        assertThatThrownBy(action::run).isInstanceOf(ForbiddenException.class).hasMessage(message);
    }

    @Test
    void moderatorCannotEditAdminThreadOrComment() {
        adminOwns();

        var edit = new ThreadUpdateRequest("A valid title", "<p>A long enough body text</p>", Visibility.PUBLIC);
        assertForbidden(() -> threads.updateThread(10L, edit, MODERATOR), "moderation.cannotEditHigherRole");
        assertForbidden(() -> comments.updateComment(20L, "<p>edited by moderator</p>", MODERATOR),
            "moderation.cannotEditHigherRole");
    }

    @Test
    void adminMayEditModeratorComment() {
        comment.setCreatedBy(userRepository.findById(MODERATOR).orElseThrow());

        comments.updateComment(20L, "<p>edited by admin</p>", ADMIN);

        assertThat(comment.getBody()).contains("edited by admin");
    }

    @Test
    void moderatorCannotShowAdminContentHiddenByItsAuthor() {
        adminOwns();
        comment.setVisible(false);
        comment.setHiddenByRole(null);

        assertForbidden(() -> comments.toggleCommentVisibility(20L, MODERATOR), "moderation.cannotShowHigherRole");
    }
}
