package com.forum.shared.web;

import com.forum.shared.error.ProblemWriter;
import com.forum.shared.i18n.MessageUtil;
import com.forum.support.TestProperties;
import com.forum.shared.security.CustomUserDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitingInterceptorTest {

    private final RateLimitingInterceptor interceptor = new RateLimitingInterceptor(
        new InMemoryRateLimitCounter(),
        new ProblemWriter(new MessageUtil(new StaticMessageSource()), JsonMapper.builder().build()),
        TestProperties.app());

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static void signIn(long userId) {
        CustomUserDetails details = new CustomUserDetails(
            "user" + userId, "x", List.of(new SimpleGrantedAuthority("ROLE_USER")), userId, "USER");
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities()));
    }

    private boolean send(String method, String path, String remoteAddr, MockHttpServletResponse response)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr(remoteAddr);
        return interceptor.preHandle(request, response, new Object());
    }

    private boolean call(String path, String remoteAddr, String forwardedFor, MockHttpServletResponse response)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setRemoteAddr(remoteAddr);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        return interceptor.preHandle(request, response, new Object());
    }

    @Test
    void blocksAfterCapacityWithTooManyRequests() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(call("/api/auth/register", "10.0.0.1", null, new MockHttpServletResponse())).isTrue();
        }
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        assertThat(call("/api/auth/register", "10.0.0.1", null, blocked)).isFalse();
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getContentType()).startsWith("application/problem+json");
        assertThat(blocked.getContentAsString()).contains("\"status\":429", "\"message\"");
    }

    @Test
    void bucketsAreSeparatePerClientAddress() throws Exception {
        for (int i = 0; i < 3; i++) {
            call("/api/auth/register", "10.0.0.1", null, new MockHttpServletResponse());
        }
        assertThat(call("/api/auth/register", "10.0.0.2", null, new MockHttpServletResponse())).isTrue();
    }

    @Test
    void forgedForwardedForHeaderDoesNotSelectBucket() throws Exception {
        for (int i = 0; i < 3; i++) {
            call("/api/auth/register", "10.0.0.1", "1.1.1." + i, new MockHttpServletResponse());
        }
        assertThat(call("/api/auth/register", "10.0.0.1", "9.9.9.9", new MockHttpServletResponse())).isFalse();
    }

    @Test
    void readsOutsideSearchPassThrough() throws Exception {
        for (int i = 0; i < 200; i++) {
            assertThat(send("GET", "/api/threads", "10.0.0.1", new MockHttpServletResponse())).isTrue();
        }
    }

    @Test
    void threadCreationIsLimitedPerUserEvenWhenTheAddressChanges() throws Exception {
        signIn(7);
        for (int i = 0; i < 10; i++) {
            assertThat(send("POST", "/api/threads", "10.0.0." + i, new MockHttpServletResponse())).isTrue();
        }
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        assertThat(send("POST", "/api/threads", "10.0.1.1", blocked)).isFalse();
        assertThat(blocked.getStatus()).isEqualTo(429);

        signIn(8);
        assertThat(send("POST", "/api/threads", "10.0.1.1", new MockHttpServletResponse())).isTrue();
    }

    @Test
    void blockedResponseTellsWhenToRetry() throws Exception {
        signIn(7);
        for (int i = 0; i < 20; i++) {
            send("POST", "/api/threads/5/comments", "10.0.0.1", new MockHttpServletResponse());
        }
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        assertThat(send("POST", "/api/threads/5/comments", "10.0.0.1", blocked)).isFalse();
        assertThat(Long.parseLong(blocked.getHeader("Retry-After"))).isBetween(1L, 60L);
    }

    @Test
    void anonymousCallersAreLimitedByAddress() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(send("POST", "/api/files/avatar", "10.0.0.1", new MockHttpServletResponse())).isTrue();
        }
        assertThat(send("POST", "/api/files/avatar", "10.0.0.1", new MockHttpServletResponse())).isFalse();
        assertThat(send("POST", "/api/files/avatar", "10.0.0.2", new MockHttpServletResponse())).isTrue();
    }

    @Test
    void searchAndChangePasswordHaveTheirOwnBudgets() throws Exception {
        signIn(7);
        for (int i = 0; i < 30; i++) {
            assertThat(send("GET", "/api/search", "10.0.0.1", new MockHttpServletResponse())).isTrue();
        }
        assertThat(send("GET", "/api/search", "10.0.0.1", new MockHttpServletResponse())).isFalse();

        for (int i = 0; i < 5; i++) {
            assertThat(send("POST", "/api/auth/change-password", "10.0.0.1", new MockHttpServletResponse())).isTrue();
        }
        assertThat(send("POST", "/api/auth/change-password", "10.0.0.1", new MockHttpServletResponse())).isFalse();
    }

    @Test
    void anyOtherWriteIsCoveredByTheCatchAllBudget() throws Exception {
        signIn(7);
        for (int i = 0; i < 60; i++) {
            assertThat(send("PUT", "/api/comments/" + i, "10.0.0.1", new MockHttpServletResponse())).isTrue();
        }
        assertThat(send("DELETE", "/api/comments/99", "10.0.0.1", new MockHttpServletResponse())).isFalse();
    }
}
