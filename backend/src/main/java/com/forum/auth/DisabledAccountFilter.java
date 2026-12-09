package com.forum.auth;

import com.forum.shared.error.ProblemWriter;
import com.forum.shared.security.CustomUserDetails;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * A disabled account is read-only: it can sign in and read, but every write is refused with 403
 * {@code account.disabled}. The exceptions are what it needs to leave that state or end its session.
 * Not a {@code @Component}: it is added to the security chain only, after the JWT filter.
 */
class DisabledAccountFilter extends OncePerRequestFilter {

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final Set<String> ALLOWED_WRITES = Set.of(
        "/api/auth/logout",
        "/api/auth/refresh",
        "/api/me/enable",
        "/api/me/enable-request"
    );

    private final ProblemWriter problemWriter;

    DisabledAccountFilter(ProblemWriter problemWriter) {
        this.problemWriter = problemWriter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null
            && auth.getPrincipal() instanceof CustomUserDetails user
            && !user.isAccountEnabled()
            && !READ_METHODS.contains(request.getMethod())
            && !ALLOWED_WRITES.contains(request.getRequestURI())) {
            problemWriter.write(response, HttpStatus.FORBIDDEN, "account.disabled");
            return;
        }
        chain.doFilter(request, response);
    }
}
