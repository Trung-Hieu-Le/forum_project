package com.forum.shared.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Counters shared by every backend instance, so the budget is per user, not per replica.
 * <p>
 * One Lua script does INCR and, on the first hit, PEXPIRE, atomically: a crash between the two calls can
 * never leave a counter without a TTL. Keys expire by themselves, so there is nothing to evict.
 * <p>
 * Availability beats strictness: if Redis is down the limiter degrades to per-instance counters instead of
 * rejecting (or waving through) all traffic.
 */
@Component
@Primary
public class RedisRateLimitCounter implements RateLimitCounter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimitCounter.class);
    private static final String PREFIX = "ratelimit:";

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final DefaultRedisScript<List> HIT_SCRIPT = new DefaultRedisScript<>("""
        local count = redis.call('INCR', KEYS[1])
        if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
        return {count, redis.call('PTTL', KEYS[1])}
        """, List.class);

    private final StringRedisTemplate redis;
    private final InMemoryRateLimitCounter fallback = new InMemoryRateLimitCounter();

    public RedisRateLimitCounter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Hit hit(String key, long windowMs) {
        try {
            List<Long> result = (List<Long>) redis.execute(HIT_SCRIPT, List.of(PREFIX + key), String.valueOf(windowMs));
            if (result == null || result.size() < 2) {
                return fallback.hit(key, windowMs);
            }
            long ttl = result.get(1);
            return new Hit(result.get(0), ttl > 0 ? ttl : windowMs);
        } catch (RuntimeException e) {
            log.warn("Rate-limit store unavailable, using per-instance counters: {}", e.toString());
            return fallback.hit(key, windowMs);
        }
    }

    @Override
    public void reset() {
        fallback.reset();
        List<String> keys = new ArrayList<>();
        try (Cursor<String> cursor = redis.scan(ScanOptions.scanOptions().match(PREFIX + "*").count(500).build())) {
            cursor.forEachRemaining(keys::add);
        } catch (RuntimeException e) {
            log.warn("Could not clear rate-limit counters: {}", e.toString());
            return;
        }
        if (!keys.isEmpty()) {
            redis.delete(keys);
        }
    }
}
