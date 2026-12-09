package com.forum.thread;

import com.forum.shared.error.ForbiddenException;
import com.forum.shared.error.ResourceNotFoundException;
import com.forum.user.User;
import com.forum.user.UserRepository;
import com.forum.user.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThreadPolicyTest {

    private static final long MEMBER = 1L;
    private static final long MODERATOR = 2L;

    @Mock ThreadRepository threadRepository;
    @Mock UserRepository userRepository;

    ThreadPolicy helper;

    @BeforeEach
    void setUp() {
        helper = new ThreadPolicy(threadRepository, userRepository);
    }

    private static ForumThread threadWith(ThreadStatus status) {
        ForumThread thread = new ForumThread();
        thread.setStatus(status);
        return thread;
    }

    private void userHasRole(long id, UserRole role) {
        User user = new User("u" + id, "u" + id + "@example.com", "hash", role);
        when(userRepository.findById(id)).thenReturn(Optional.of(user));
    }

    @Test
    void activeThreadIsWritableByMembers() {
        assertThatCode(() -> helper.requireWritableThread(threadWith(ThreadStatus.ACTIVE), MEMBER))
            .doesNotThrowAnyException();
    }

    @Test
    void lockedAndArchivedThreadsRejectMemberWrites() {
        userHasRole(MEMBER, UserRole.USER);
        for (ThreadStatus status : new ThreadStatus[] {ThreadStatus.LOCKED, ThreadStatus.ARCHIVED}) {
            assertThatThrownBy(() -> helper.requireWritableThread(threadWith(status), MEMBER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("thread.locked");
        }
    }

    @Test
    void staffMayStillWriteToLockedThread() {
        userHasRole(MODERATOR, UserRole.MODERATOR);
        assertThatCode(() -> helper.requireWritableThread(threadWith(ThreadStatus.LOCKED), MODERATOR))
            .doesNotThrowAnyException();
    }

    @Test
    void deletedThreadIsNotFoundForEveryone() {
        assertThatThrownBy(() -> helper.requireWritableThread(threadWith(ThreadStatus.DELETED), MODERATOR))
            .isInstanceOf(ResourceNotFoundException.class);
    }
}
