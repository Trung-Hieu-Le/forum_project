package com.forum.auth;

import com.forum.support.IntegrationTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Lockout threshold (10 by default), reset on success, and that the name is matched case-insensitively. */
class LoginAttemptTrackerTest extends IntegrationTestBase {

    private static final String USER = "Locked.User";

    @Autowired LoginAttemptTracker tracker;
    @Autowired StringRedisTemplate redis;

    @AfterEach
    void cleanUp() {
        tracker.clear(USER);
    }

    @Test
    void locksAfterTheConfiguredNumberOfFailures() {
        for (int i = 0; i < 9; i++) {
            tracker.recordFailure(USER);
        }
        assertThat(tracker.isLocked(USER)).isFalse();

        tracker.recordFailure(USER);
        assertThat(tracker.isLocked(USER)).isTrue();
        assertThat(redis.getExpire("login-fail:locked.user")).isPositive();
    }

    @Test
    void usernameCaseDoesNotCreateAFreshBudget() {
        for (int i = 0; i < 10; i++) {
            tracker.recordFailure(USER.toUpperCase());
        }

        assertThat(tracker.isLocked(USER.toLowerCase())).isTrue();
    }

    @Test
    void successfulLoginClearsTheCount() {
        for (int i = 0; i < 10; i++) {
            tracker.recordFailure(USER);
        }
        tracker.clear(USER);

        assertThat(tracker.isLocked(USER)).isFalse();
    }
}
