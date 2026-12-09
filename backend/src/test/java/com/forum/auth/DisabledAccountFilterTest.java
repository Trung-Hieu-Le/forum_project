package com.forum.auth;

import com.forum.shared.error.ProblemWriter;
import com.forum.shared.security.CustomUserDetails;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DisabledAccountFilterTest {

    private final ProblemWriter problemWriter = mock(ProblemWriter.class);
    private final FilterChain chain = mock(FilterChain.class);
    private final DisabledAccountFilter filter = new DisabledAccountFilter(problemWriter);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void signedIn(boolean accountEnabled) {
        CustomUserDetails user = new CustomUserDetails("u", "p", List.of(), 1L, "USER", accountEnabled);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private void run(String method, String uri) throws Exception {
        filter.doFilter(new MockHttpServletRequest(method, uri), new MockHttpServletResponse(), chain);
    }

    @Test
    void disabledAccountCannotWrite() throws Exception {
        signedIn(false);
        run("POST", "/api/threads");
        run("DELETE", "/api/threads/1/follow");
        verify(chain, never()).doFilter(any(), any());
        verify(problemWriter, org.mockito.Mockito.times(2)).write(any(), eq(HttpStatus.FORBIDDEN), eq("account.disabled"));
    }

    @Test
    void disabledAccountCanReadAndLeaveTheState() throws Exception {
        signedIn(false);
        run("GET", "/api/threads");
        run("POST", "/api/auth/logout");
        run("POST", "/api/auth/refresh");
        run("POST", "/api/me/enable");
        run("POST", "/api/me/enable-request");
        verify(chain, org.mockito.Mockito.times(5)).doFilter(any(), any());
        verify(problemWriter, never()).write(any(), any(), any());
    }

    @Test
    void trailingSlashOnAnAllowedPathStaysBlocked() throws Exception {
        signedIn(false);
        run("POST", "/api/me/enable/");
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void enabledAndAnonymousRequestsPass() throws Exception {
        run("POST", "/api/threads"); // anonymous: the security chain decides, not this filter
        signedIn(true);
        run("POST", "/api/threads");
        verify(chain, org.mockito.Mockito.times(2)).doFilter(any(), any());
    }
}
