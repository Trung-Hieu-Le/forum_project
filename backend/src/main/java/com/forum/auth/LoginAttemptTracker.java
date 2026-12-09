package com.forum.auth;

import com.forum.shared.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;

/**
 * Per-account brake on password guessing. The IP rate limit stops one address; this one stops a botnet
 * rotating addresses against a single account. After {@code maxFailedLogins} wrong passwords the account
 * refuses logins (even with the right password) until the lockout expires, and a successful login clears
 * the count.
 * <p>
 * Keyed by the submitted name whether or not that account exists, so the response never reveals which names
 * are registered. The lockout is short (default 15 min) because anyone can lock a known username; a longer
 * one would be a denial-of-service lever. If Redis is unreachable the check fails open: the IP limit and
 * bcrypt cost still apply, and users are not locked out by an infrastructure outage.
 */
@Component
class LoginAttemptTracker {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptTracker.class);
    private static final String PREFIX = "login-fail:";

    private final StringRedisTemplate redis;
    private final int maxFailures;
    private final Duration lockout;

    public LoginAttemptTracker(StringRedisTemplate redis, AppProperties properties) {
        this.redis = redis;
        this.maxFailures = properties.auth().maxFailedLogins();
        this.lockout = Duration.ofMinutes(properties.auth().lockoutMinutes());
    }

    public boolean isLocked(String username) {
        try {
            String value = redis.opsForValue().get(key(username));
            return value != null && Long.parseLong(value) >= maxFailures;
        } catch (RuntimeException e) {
            log.warn("Login-attempt store unavailable, not enforcing lockout: {}", e.toString());
            return false;
        }
    }

    public void recordFailure(String username) {
        try {
            String key = key(username);
            Long count = redis.opsForValue().increment(key);
            // The window starts at the first failure and ends max(TTL) later; reaching the limit restarts it
            // so the lockout always lasts a full period from the last attempt that tripped it.
            if (count != null && (count == 1 || count == maxFailures)) {
                redis.expire(key, lockout);
            }
        } catch (RuntimeException e) {
            log.warn("Login-attempt store unavailable, failure not recorded: {}", e.toString());
        }
    }

    public void clear(String username) {
        try {
            redis.delete(key(username));
        } catch (RuntimeException e) {
            log.warn("Login-attempt store unavailable, count not cleared: {}", e.toString());
        }
    }

    private static String key(String username) {
        return PREFIX + username.strip().toLowerCase(Locale.ROOT);
    }
}
