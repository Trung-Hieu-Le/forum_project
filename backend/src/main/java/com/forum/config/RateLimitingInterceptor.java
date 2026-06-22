package com.forum.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lightweight in-memory fixed-window rate limiter for sensitive auth endpoints.
 * No external dependency required: each client IP + endpoint pair gets a counter
 * that resets at the end of its time window.
 */
@Component
public class RateLimitingInterceptor implements HandlerInterceptor {

    private final Map<String, Window> cache = new ConcurrentHashMap<>();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {

        String requestPath = request.getRequestURI();

        // Login: 5 attempts per minute
        if (requestPath.contains("/api/auth/login")) {
            return checkRateLimit(request, response, "login", 5, 1);
        }

        // Register: 3 attempts per minute
        if (requestPath.contains("/api/auth/register")) {
            return checkRateLimit(request, response, "register", 3, 1);
        }

        // Forgot password: 3 attempts per 5 minutes
        if (requestPath.contains("/api/auth/forgot-password")) {
            return checkRateLimit(request, response, "forgot-password", 3, 5);
        }

        return true;
    }

    private boolean checkRateLimit(HttpServletRequest request, HttpServletResponse response,
                                   String limitName, int capacity, int durationMinutes) throws Exception {
        String clientIp = getClientIp(request);
        String key = clientIp + ":" + limitName;
        long windowMs = durationMinutes * 60_000L;
        long now = System.currentTimeMillis();

        Window window = cache.compute(key, (k, existing) -> {
            if (existing == null || now - existing.startMs >= windowMs) {
                return new Window(now);
            }
            return existing;
        });

        if (window.count.incrementAndGet() <= capacity) {
            return true;
        }

        response.setStatus(429); // Too Many Requests
        response.setContentType("application/json");
        response.getWriter().write(
                "{\"status\":\"error\",\"type\":\"ERROR\",\"message\":\"Too many requests. Please try again later.\"}");
        return false;
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("X-Real-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        // Get first IP in case of multiple values
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }

    /** A single fixed time window: when it started and how many requests it has seen. */
    private static final class Window {
        private final long startMs;
        private final AtomicInteger count = new AtomicInteger(0);

        Window(long startMs) {
            this.startMs = startMs;
        }
    }
}
