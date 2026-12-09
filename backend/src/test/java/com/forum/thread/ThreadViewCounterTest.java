package com.forum.thread;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class ThreadViewCounterTest {

    private final ThreadRepository repository = mock(ThreadRepository.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> ops = mockOps();
    private final ThreadViewCounter counter = new ThreadViewCounter(repository, redis, 24);

    @Test
    void flushWritesOneBatchedUpdatePerThread() {
        counter.record(1L, null);
        counter.record(1L, null);
        counter.record(2L, null);

        counter.flush();

        verify(repository).addViews(1L, 2L);
        verify(repository).addViews(2L, 1L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void flushDoesNothingWhenNobodyViewedAnything() {
        counter.flush();

        verify(repository, never()).addViews(anyLong(), anyLong());
    }

    @Test
    void aFlushedViewIsNotWrittenTwice() {
        counter.record(1L, null);
        counter.flush();
        counter.flush();

        verify(repository, times(1)).addViews(1L, 1L);
    }

    @Test
    void viewsAreKeptWhenTheDatabaseWriteFails() {
        counter.record(1L, null);
        doThrow(new IllegalStateException("db down")).doNothing().when(repository).addViews(1L, 1L);

        counter.flush();   // fails, views stay pending
        counter.flush();   // succeeds

        verify(repository, times(2)).addViews(1L, 1L);
    }

    @Test
    void noViewIsLostWhenManyThreadsRecordWhileFlushing() throws Exception {
        int threads = 16;
        int perThread = 5_000;
        long[] written = new long[1];
        org.mockito.Mockito.doAnswer(inv -> {
            synchronized (written) { written[0] += inv.<Long>getArgument(1); }
            return null;
        }).when(repository).addViews(anyLong(), anyLong());

        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads + 1)) {
            List<Future<?>> jobs = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                jobs.add(pool.submit(() -> {
                    go.await();
                    for (int n = 0; n < perThread; n++) {
                        counter.record(1L + (n % 3), null);
                    }
                    return null;
                }));
            }
            Future<?> flusher = pool.submit(() -> {
                go.await();
                for (int n = 0; n < 200; n++) {
                    counter.flush();
                }
                return null;
            });
            go.countDown();
            for (Future<?> job : jobs) {
                job.get();
            }
            flusher.get();
        }
        counter.flush();

        assertThat(written[0]).isEqualTo((long) threads * perThread);
    }

    @SuppressWarnings("unchecked")
    private ValueOperations<String, String> mockOps() {
        ValueOperations<String, String> o = mock(ValueOperations.class);
        org.mockito.Mockito.when(redis.opsForValue()).thenReturn(o);
        return o;
    }

    @Test
    void sameViewerIsCountedOncePerWindow() {
        org.mockito.Mockito.when(ops.setIfAbsent("view:1:u:7", "1", Duration.ofHours(24)))
            .thenReturn(true, false);

        assertThat(counter.record(1L, "u:7")).isTrue();
        assertThat(counter.record(1L, "u:7")).isFalse();
        counter.flush();

        verify(repository).addViews(1L, 1L);
    }

    @Test
    void viewIsCountedWhenRedisIsDown() {
        org.mockito.Mockito.when(ops.setIfAbsent(org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(Duration.class)))
            .thenThrow(new IllegalStateException("redis down"));

        assertThat(counter.record(1L, "ip:1.2.3.4")).isTrue();
    }
}
