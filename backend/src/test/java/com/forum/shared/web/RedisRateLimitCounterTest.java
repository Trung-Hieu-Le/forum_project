package com.forum.shared.web;

import com.forum.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** The production counter against a real Redis: shared state, TTL set on the first hit, reset clears it. */
class RedisRateLimitCounterTest extends IntegrationTestBase {

    @Autowired RedisRateLimitCounter counter;
    @Autowired StringRedisTemplate redis;

    @Test
    void countsHitsInOneSharedWindowAndExpiresTheKey() {
        RateLimitCounter.Hit first = counter.hit("user-1:write", 60_000L);
        RateLimitCounter.Hit second = counter.hit("user-1:write", 60_000L);
        RateLimitCounter.Hit other = counter.hit("user-2:write", 60_000L);

        assertThat(first.count()).isEqualTo(1);
        assertThat(second.count()).isEqualTo(2);
        assertThat(other.count()).isEqualTo(1);
        assertThat(second.retryAfterMs()).isBetween(1L, 60_000L);
        assertThat(redis.getExpire("ratelimit:user-1:write")).isPositive();
    }

    @Test
    void anotherInstanceSeesTheSameCounter() {
        counter.hit("shared:key", 60_000L);
        // A second backend instance is just another client of the same Redis key.
        Long seenByOtherInstance = redis.opsForValue().increment("ratelimit:shared:key");

        assertThat(seenByOtherInstance).isEqualTo(2);
    }

    @Test
    void resetRemovesEveryCounter() {
        counter.hit("a:b", 60_000L);
        counter.reset();

        assertThat(redis.hasKey("ratelimit:a:b")).isFalse();
        assertThat(counter.hit("a:b", 60_000L).count()).isEqualTo(1);
    }
}
