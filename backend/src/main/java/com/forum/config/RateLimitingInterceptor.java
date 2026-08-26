package com.forum.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class RateLimitingInterceptor implements HandlerInterceptor {

    private static final Set<String> TRUSTED_PROXIES = Set.of(
        "127.0.0.1", "0:0:0:0:0:0:0:1", "::1"
    );

    private final Map<String, Window> cache = new ConcurrentHashMap<>();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {

        String requestPath = request.getRequestURI();

        if (requestPath.contains("/api/auth/login")) {
            return checkRateLimit(request, response, "login", 5, 1);
        }

        if (requestPath.contains("/api/auth/register")) {
            return checkRateLimit(request, response, "register", 3, 1);
        }

        if (requestPath.contains("/api/auth/forgot-password")) {
            return checkRateLimit(request, response, "forgot-password", 3, 5);
        }

        if (requestPath.contains("/api/auth/reset-password")) {
            return checkRateLimit(request, response, "reset-password", 5, 5);
        }

        if (requestPath.contains("/api/auth/refresh-token")) {
            return checkRateLimit(request, response, "refresh-token", 10, 1);
        }

        return true;
    }

    private boolean checkRateLimit(HttpServletRequest request, HttpServletResponse response,
                                   String limitName, int capacity, int durationMinutes) throws Exception {
        long windowMs = durationMinutes * 60_000L;
        long now = System.currentTimeMillis();
        evictStaleWindows(now, windowMs);

        String clientIp = getClientIp(request);
        String key = clientIp + ":" + limitName;

        Window window = cache.compute(key, (k, existing) -> {
            if (existing == null || now - existing.startMs >= windowMs) {
                return new Window(now);
            }
            return existing;
        });

        if (window.count.incrementAndGet() <= capacity) {
            return true;
        }

        response.setStatus(429);
        response.setContentType("application/json");
        response.getWriter().write(
                "{\"status\":\"error\",\"type\":\"ERROR\",\"message\":\"Too many requests. Please try again later.\"}");
        return false;
    }

    private void evictStaleWindows(long now, long windowMs) {
        cache.entrySet().removeIf(entry -> now - entry.getValue().startMs >= windowMs * 2L);
    }

    private String getClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (isTrustedProxy(remoteAddr)) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank() && !"unknown".equalsIgnoreCase(forwarded)) {
                return forwarded.split(",")[0].trim();
            }
            String realIp = request.getHeader("X-Real-IP");
            if (realIp != null && !realIp.isBlank() && !"unknown".equalsIgnoreCase(realIp)) {
                return realIp.trim();
            }
        }
        return remoteAddr;
    }

    private boolean isTrustedProxy(String remoteAddr) {
        return TRUSTED_PROXIES.contains(remoteAddr);
    }

    private static final class Window {
        private final long startMs;
        private final AtomicInteger count = new AtomicInteger(0);

        Window(long startMs) {
            this.startMs = startMs;
        }
    }
}
