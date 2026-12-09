package com.forum.shared.web;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Per-JVM counters. Used on its own in tests and as the fallback when Redis is unreachable. */
public class InMemoryRateLimitCounter implements RateLimitCounter {

    private static final long EVICTION_INTERVAL_MS = 60_000L;
    private static final long MAX_WINDOW_MS = 10 * 60_000L;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong lastEvictionMs = new AtomicLong();

    @Override
    public Hit hit(String key, long windowMs) {
        long now = System.currentTimeMillis();
        evictStaleWindows(now);
        Window window = windows.compute(key, (k, existing) ->
            existing == null || now - existing.startMs >= windowMs ? new Window(now) : existing);
        return new Hit(window.count.incrementAndGet(), Math.max(1L, window.startMs + windowMs - now));
    }

    @Override
    public void reset() {
        windows.clear();
    }

    /**
     * Drops windows idle for longer than the longest window. Runs at most once a minute: scanning the whole
     * map on every request would make a flood of distinct clients slower to serve than to send.
     */
    private void evictStaleWindows(long now) {
        long last = lastEvictionMs.get();
        if (now - last < EVICTION_INTERVAL_MS || !lastEvictionMs.compareAndSet(last, now)) {
            return;
        }
        windows.entrySet().removeIf(entry -> now - entry.getValue().startMs >= MAX_WINDOW_MS * 2L);
    }

    private static final class Window {
        private final long startMs;
        private final AtomicInteger count = new AtomicInteger();

        Window(long startMs) {
            this.startMs = startMs;
        }
    }
}
