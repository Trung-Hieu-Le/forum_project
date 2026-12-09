package com.forum.thread;

import lombok.extern.slf4j.Slf4j;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts thread views in memory and writes them to MySQL in batches, so reading a thread no longer costs a
 * database UPDATE per view. {@code merge} (increment) and {@code remove} (drain) are each atomic per key, so a
 * view is either in the batch being written or in the next one, never lost. Trade-off: views of the last few
 * seconds are lost if the process is killed (a graceful shutdown flushes them).
 * <p>
 * A viewer (user id, or client IP for guests) counts once per thread per window: Redis {@code SET NX EX}
 * on {@code view:{thread}:{viewer}} decides, and the key is shared by every backend instance. If Redis is
 * unreachable the view is counted anyway (availability over strictness).
 */
@Component
@Slf4j
class ThreadViewCounter {

    private final ConcurrentHashMap<Long, Long> pending = new ConcurrentHashMap<>();
    private static final String KEY_PREFIX = "view:";

    private final ThreadRepository threads;
    private final StringRedisTemplate redis;
    private final Duration window;

    public ThreadViewCounter(ThreadRepository threads, StringRedisTemplate redis,
                             @Value("${app.views.dedup-window-hours:24}") long windowHours) {
        this.threads = threads;
        this.redis = redis;
        this.window = Duration.ofHours(windowHours);
    }

    /** @return true if this viewer had not viewed the thread inside the window, so the view was counted */
    public boolean record(Long threadId, String viewer) {
        if (isRepeat(threadId, viewer)) {
            return false;
        }
        pending.merge(threadId, 1L, Long::sum);
        return true;
    }

    private boolean isRepeat(Long threadId, String viewer) {
        if (viewer == null || viewer.isBlank()) {
            return false;
        }
        try {
            Boolean first = redis.opsForValue().setIfAbsent(KEY_PREFIX + threadId + ":" + viewer, "1", window);
            return Boolean.FALSE.equals(first);
        } catch (RuntimeException e) {
            log.debug("View de-duplication unavailable, counting the view", e);
            return false;
        }
    }

    @Scheduled(fixedDelayString = "${app.views.flush-interval-ms:5000}")
    @PreDestroy
    public void flush() {
        List<Long> ids = new ArrayList<>(pending.keySet());
        for (Long id : ids) {
            Long views = pending.remove(id);
            if (views == null) {
                continue;
            }
            try {
                threads.addViews(id, views);
            } catch (RuntimeException e) {
                pending.merge(id, views, Long::sum);   // keep them for the next flush
                log.warn("Could not flush {} views of thread {}", views, id, e);
            }
        }
    }
}
