package com.forum.auth;

import com.forum.shared.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/** Builds and reads the HttpOnly refresh cookie, so no other class knows its name or attributes. */
@Component
class RefreshCookie {

    static final String NAME = "forum_refresh";
    private static final String PATH = "/api/auth";

    private final boolean secure;
    private final Duration maxAge;

    public RefreshCookie(AppProperties app, JwtProperties jwt) {
        this.secure = app.auth().refreshCookieSecure();
        this.maxAge = Duration.ofMillis(jwt.refreshExpirationMs());
    }

    /** Value of the {@code Set-Cookie} header that stores the token. */
    public String issue(String token) {
        return build(token, maxAge).toString();
    }

    /** Value of the {@code Set-Cookie} header that deletes the cookie. */
    public String clear() {
        return build("", Duration.ZERO).toString();
    }

    public Optional<String> read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (NAME.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
                return Optional.of(cookie.getValue());
            }
        }
        return Optional.empty();
    }

    private ResponseCookie build(String value, Duration age) {
        return ResponseCookie.from(NAME, value)
            .httpOnly(true)
            .secure(secure)
            .sameSite("Strict")
            .path(PATH)
            .maxAge(age)
            .build();
    }
}
