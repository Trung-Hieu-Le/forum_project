package com.forum.shared.web;

import com.forum.shared.config.AppProperties;
import com.forum.shared.error.ProblemWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.forum.shared.security.CustomUserDetails;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.AntPathMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.List;
import java.util.Set;

/**
 * Fixed-window rate limiter. Two groups of rules:
 * <ul>
 *   <li>the unauthenticated auth endpoints, keyed by client address;</li>
 *   <li>the endpoints that write data or are expensive (create thread/comment, upload, search, change
 *       password, any other write), keyed by the signed-in user so one account cannot flood the forum by
 *       rotating addresses, falling back to the client address for anonymous callers.</li>
 * </ul>
 * Counters live in a {@link RateLimitCounter} (Redis in production, so the budget is shared by all instances).
 * <p>
 * The client address is {@link HttpServletRequest#getRemoteAddr()}. Behind nginx it is resolved by Tomcat's
 * remote-IP valve ({@code server.forward-headers-strategy=native}), which only trusts {@code X-Forwarded-For}
 * entries added by internal proxies, so a client cannot choose its own bucket by forging the header.
 */
@Component
public class RateLimitingInterceptor implements HandlerInterceptor {

    private record Rule(String pathFragment, String name, int capacity, int windowMinutes) {}

    /** {@code methods} empty = any method. First matching rule wins, so specific rules come before the catch-all. */
    private record UserRule(Set<String> methods, String pathPattern, String name, int capacity, int windowMinutes) {
        boolean matches(String method, String path, AntPathMatcher matcher) {
            return (methods.isEmpty() || methods.contains(method)) && matcher.match(pathPattern, path);
        }
    }

    private static final Set<String> WRITES = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final Set<String> POST = Set.of("POST");
    private static final Set<String> GET = Set.of("GET");

    private static final List<UserRule> USER_RULES = List.of(
        new UserRule(POST, "/api/threads", "thread-create", 10, 10),
        new UserRule(POST, "/api/threads/*/comments", "comment-create", 20, 1),
        new UserRule(POST, "/api/files/avatar", "avatar-upload", 5, 10),
        new UserRule(POST, "/api/auth/change-password", "change-password", 5, 5),
        new UserRule(GET, "/api/search", "search", 30, 1),
        new UserRule(GET, "/api/threads/search", "search", 30, 1),
        // Catch-all for every other write (edit, delete, hide, settings, admin actions).
        new UserRule(WRITES, "/api/**", "write", 60, 1)
    );

    private static final List<Rule> RULES = List.of(
        new Rule("/api/auth/login", "login", 5, 1),
        new Rule("/api/auth/register", "register", 3, 1),
        new Rule("/api/auth/forgot-password", "forgot-password", 3, 5),
        new Rule("/api/auth/reset-password", "reset-password", 5, 5),
        new Rule("/api/auth/resend-verification", "resend-verification", 3, 5),
        new Rule("/api/auth/verify-email", "verify-email", 10, 5),
        new Rule("/api/auth/refresh", "refresh", 30, 1)
    );

    private final AntPathMatcher pathMatcher = new AntPathMatcher();
    private final RateLimitCounter counter;
    private final ProblemWriter problemWriter;
    private final int multiplier;

    public RateLimitingInterceptor(RateLimitCounter counter, ProblemWriter problemWriter, AppProperties properties) {
        this.counter = counter;
        this.problemWriter = problemWriter;
        this.multiplier = properties.auth().rateLimitMultiplier();
    }

    /** Forgets all counters (used by tests that share one client IP). */
    public void reset() {
        counter.reset();
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String path = request.getRequestURI();
        for (Rule rule : RULES) {
            if (path.contains(rule.pathFragment())) {
                return checkRateLimit(request.getRemoteAddr(), response, rule.name(), rule.capacity(), rule.windowMinutes());
            }
        }
        for (UserRule rule : USER_RULES) {
            if (rule.matches(request.getMethod(), path, pathMatcher)) {
                return checkRateLimit(clientKey(request), response, rule.name(), rule.capacity(), rule.windowMinutes());
            }
        }
        return true;
    }

    /** The signed-in user, else the client address. Runs after the security filters, so the context is populated. */
    private static String clientKey(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof CustomUserDetails details) {
            return "user-" + details.getId();
        }
        return request.getRemoteAddr();
    }

    private boolean checkRateLimit(String client, HttpServletResponse response, String name, int capacity,
                                   int windowMinutes) throws Exception {
        long windowMs = windowMinutes * 60_000L;
        RateLimitCounter.Hit hit = counter.hit(client + ":" + name, windowMs);
        if (hit.count() <= (long) capacity * multiplier) {
            return true;
        }
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1L, (hit.retryAfterMs() + 999L) / 1000L)));
        problemWriter.write(response, HttpStatus.TOO_MANY_REQUESTS, "error.tooManyRequests");
        return false;
    }
}
