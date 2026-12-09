package com.forum.auth;

import com.forum.shared.config.AppProperties;
import com.forum.shared.error.AuthException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Ends the Google redirect flow. On success the forum session lives only in the HttpOnly refresh cookie; the
 * browser is sent to the SPA callback page, which exchanges the cookie for an access token. No token ever
 * appears in a URL.
 */
@Component
class GoogleLoginHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler {
    private static final Logger log = LoggerFactory.getLogger(GoogleLoginHandler.class);

    private final GoogleAuthService googleAuthService;
    private final RefreshCookie refreshCookie;
    private final String frontendUrl;

    public GoogleLoginHandler(GoogleAuthService googleAuthService, RefreshCookie refreshCookie, AppProperties app) {
        this.googleAuthService = googleAuthService;
        this.refreshCookie = refreshCookie;
        this.frontendUrl = app.frontendUrl().replaceAll("/+$", "");
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        try {
            OidcUser oidc = (OidcUser) authentication.getPrincipal();
            AuthSession session = googleAuthService.login(new GoogleProfile(
                oidc.getSubject(), oidc.getEmail(),
                Boolean.TRUE.equals(oidc.getEmailVerified()), oidc.getFullName()));
            response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.issue(session.refreshToken()));
            finish(request, response, "/auth/callback");
        } catch (AuthException e) {
            log.warn("Google login refused: {}", e.getMessage());
            finish(request, response, "/login?error=" + e.getMessage());
        }
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        log.warn("Google login failed: {}", exception.getMessage());
        finish(request, response, "/login?error=googleLogin.invalid");
    }

    /** The temporary HTTP session only carried state/PKCE for the redirect round trip. */
    private void finish(HttpServletRequest request, HttpServletResponse response, String path) throws IOException {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        response.sendRedirect(frontendUrl + path);
    }
}
