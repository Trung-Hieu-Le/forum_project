package com.forum.auth;

import com.forum.shared.config.AppProperties;
import com.forum.shared.error.ForbiddenException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

/**
 * Defence in depth for cookie-authenticated endpoints (refresh/logout) on top of SameSite=Strict:
 * a request carrying an {@code Origin} header must come from a known frontend origin.
 */
@Component
class OriginGuard {

    private final Set<String> allowed = new HashSet<>();

    public OriginGuard(AppProperties app) {
        allowed.addAll(app.cors().allowedOrigins());
        allowed.add(app.frontendUrl().replaceAll("/+$", ""));
    }

    public void check(HttpServletRequest request) {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null && !allowed.contains(origin)) {
            throw new ForbiddenException("auth.originNotAllowed");
        }
    }
}
