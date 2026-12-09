package com.forum.auth;

import com.forum.shared.error.AuthException;
import com.forum.support.TestProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GoogleLoginHandlerTest {

    private final GoogleAuthService googleAuth = mock(GoogleAuthService.class);
    private final RefreshCookie cookie = new RefreshCookie(TestProperties.app(), TestProperties.jwt("x".repeat(40)));
    private GoogleLoginHandler handler;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        handler = new GoogleLoginHandler(googleAuth, cookie, TestProperties.app());
        request = new MockHttpServletRequest();
        request.getSession(true);
        response = new MockHttpServletResponse();
    }

    private static Authentication google() {
        OidcUser oidc = mock(OidcUser.class);
        when(oidc.getSubject()).thenReturn("sub");
        when(oidc.getEmail()).thenReturn("a@example.com");
        when(oidc.getEmailVerified()).thenReturn(true);
        Authentication auth = mock(Authentication.class);
        when(auth.getPrincipal()).thenReturn(oidc);
        return auth;
    }

    @Test
    void successSetsRefreshCookieAndRedirectsWithoutAnyTokenInUrl() throws Exception {
        when(googleAuth.login(any())).thenReturn(new AuthSession("access", "refresh-secret", null));

        handler.onAuthenticationSuccess(request, response, google());

        assertThat(response.getRedirectedUrl()).endsWith("/auth/callback").doesNotContain("access", "refresh-secret");
        assertThat(response.getHeader("Set-Cookie")).contains("forum_refresh=refresh-secret").contains("HttpOnly");
        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void refusedAccountRedirectsToLoginWithReasonAndNoCookie() throws Exception {
        when(googleAuth.login(any())).thenThrow(new AuthException("googleLogin.emailNotVerifiedLocally"));

        handler.onAuthenticationSuccess(request, response, google());

        assertThat(response.getRedirectedUrl()).endsWith("/login?error=googleLogin.emailNotVerifiedLocally");
        assertThat(response.getHeader("Set-Cookie")).isNull();
    }

    @Test
    void failureRedirectsToLogin() throws Exception {
        handler.onAuthenticationFailure(request, response, new BadCredentialsException("bad"));

        assertThat(response.getRedirectedUrl()).endsWith("/login?error=googleLogin.invalid");
    }
}
