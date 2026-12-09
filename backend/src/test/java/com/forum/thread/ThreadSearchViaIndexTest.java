package com.forum.thread;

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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Thread search goes through the Elasticsearch index, keeps its ranking, and falls back to MySQL without it. */
@ExtendWith(MockitoExtension.class)
class ThreadSearchViaIndexTest {

    private static final long VIEWER = 5L;
    private static final Pageable PAGE = PageRequest.of(0, 10);

    @Mock ThreadRepository threadRepository;
    @Mock TopicRepository topicRepository;
    @Mock UserRepository userRepository;
    @Mock ThreadMapper threadMapper;
    @Mock CacheManager cacheManager;
    @Mock ThreadViewCounter viewCounter;
    @Mock ThreadSearchIndex index;

    ThreadQueryService threads;

    @BeforeEach
    void setUp() {
        ThreadPolicy policy = new ThreadPolicy(threadRepository, userRepository);
        threads = new ThreadQueryService(threadRepository, topicRepository, userRepository, threadMapper, policy,
            cacheManager, viewCounter, index);
        User viewer = new User("v", "v@example.com", "hash", UserRole.USER);
        viewer.setId(VIEWER);
        lenient().when(userRepository.findById(VIEWER)).thenReturn(Optional.of(viewer));
        lenient().when(threadMapper.toResponse(any(ForumThread.class))).thenAnswer(inv -> response(inv.getArgument(0)));
    }

    private static ThreadResponse response(ForumThread t) {
        ThreadResponse r = org.mockito.Mockito.mock(ThreadResponse.class);
        lenient().when(r.id()).thenReturn(t.getId());
        return r;
    }

    private ForumThread thread(long id, ThreadStatus status, Visibility visibility, long ownerId) {
        User owner = new User("o" + ownerId, "o@example.com", "hash", UserRole.USER);
        owner.setId(ownerId);
        ForumThread t = new ForumThread();
        t.setId(id);
        t.setStatus(status);
        t.setVisibility(visibility);
        t.setCreatedBy(owner);
        return t;
    }

    @Test
    void resultsKeepTheIndexRankingNotTheDatabaseOrder() {
        when(index.searchThreadIds("kafka", VIEWER, false, PAGE)).thenReturn(Optional.of(new PageImpl<>(List.of(3L, 1L), PAGE, 2)));
        when(threadRepository.findByIdIn(List.of(3L, 1L))).thenReturn(List.of(
            thread(1, ThreadStatus.ACTIVE, Visibility.PUBLIC, 9), thread(3, ThreadStatus.ACTIVE, Visibility.PUBLIC, 9)));

        Page<ThreadResponse> page = threads.searchThreads("kafka", PAGE, VIEWER);

        assertThat(page.getContent()).extracting(ThreadResponse::id).containsExactly(3L, 1L);
        verify(threadRepository, never()).searchVisibleByKeyword(any(), any(), any(), anyLong(), anyBoolean(), any());
    }

    private void databaseHasOneMatch() {
        when(threadRepository.searchVisibleByKeyword(eq("kafka"), any(), any(), eq(VIEWER), eq(false), eq(PAGE)))
            .thenReturn(new PageImpl<>(List.of(thread(7, ThreadStatus.ACTIVE, Visibility.PUBLIC, 9)), PAGE, 1));
    }

    @Test
    void aStaleIndexEntryForAThreadHiddenOrDeletedSinceIsNeverReturnedAndTheDatabaseAnswersInstead() {
        when(index.searchThreadIds("kafka", VIEWER, false, PAGE)).thenReturn(Optional.of(new PageImpl<>(List.of(1L, 2L, 3L), PAGE, 3)));
        when(threadRepository.findByIdIn(List.of(1L, 2L, 3L))).thenReturn(List.of(
            thread(1, ThreadStatus.DELETED, Visibility.PUBLIC, 9),
            thread(2, ThreadStatus.ACTIVE, Visibility.PRIVATE, 9),
            thread(3, ThreadStatus.ACTIVE, Visibility.PRIVATE, VIEWER)));
        databaseHasOneMatch();

        Page<ThreadResponse> page = threads.searchThreads("kafka", PAGE, VIEWER);

        assertThat(page.getContent()).extracting(ThreadResponse::id).containsExactly(7L);
        assertThat(page.getTotalElements()).isEqualTo(1);
    }

    @Test
    void anEmptyIndexFallsBackToTheDatabase() {
        when(index.searchThreadIds("kafka", VIEWER, false, PAGE)).thenReturn(Optional.of(new PageImpl<>(List.of(), PAGE, 0)));
        databaseHasOneMatch();

        Page<ThreadResponse> page = threads.searchThreads("kafka", PAGE, VIEWER);

        assertThat(page.getContent()).extracting(ThreadResponse::id).containsExactly(7L);
        verify(threadRepository, never()).findByIdIn(any());
    }

    @Test
    void fallsBackToTheDatabaseWhenTheIndexIsUnavailable() {
        when(index.searchThreadIds(any(), any(), anyBoolean(), any())).thenReturn(Optional.empty());
        when(threadRepository.searchVisibleByKeyword(eq("50!%"), any(), any(), eq(VIEWER), eq(false), eq(PAGE)))
            .thenReturn(new PageImpl<>(List.of(thread(1, ThreadStatus.ACTIVE, Visibility.PUBLIC, 9)), PAGE, 1));

        Page<ThreadResponse> page = threads.searchThreads("50%", PAGE, VIEWER);

        assertThat(page.getContent()).hasSize(1);
    }
}
