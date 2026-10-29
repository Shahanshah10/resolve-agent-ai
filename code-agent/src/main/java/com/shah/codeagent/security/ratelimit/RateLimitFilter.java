package com.shah.codeagent.security.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-instance fixed-window limiter. Use a shared gateway/Redis limiter for multi-replica deployments.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RateLimitFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final long WINDOW_MILLIS = 60_000L;
    private final RateLimitProperties properties;
    private final Clock clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(RateLimitProperties properties) {
        this(properties, Clock.systemUTC());
    }

    RateLimitFilter(RateLimitProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain chain)
            throws ServletException, IOException {
        String client = request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
        boolean webhook = "/api/v1/webhooks/github".equals(request.getRequestURI());
        int limit = webhook ? properties.getWebhookRequestsPerMinute() : properties.getRequestsPerMinute();
        String key = (webhook ? "webhook:" : "api:") + client;
        long now = clock.millis();
        Window window = windowFor(key, now);
        if (window == null) {
            log.warn("rate_limit capacity_exhausted peer={} path={}", client, request.getRequestURI());
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType("application/problem+json");
            response.getWriter().write("{\"title\":\"Rate limit capacity reached\",\"status\":429}");
            return;
        }

        if (!window.tryConsume(limit)) {
            log.warn("rate_limit exceeded peer={} path={} limit={}", client, request.getRequestURI(), limit);
            response.setStatus(429);
            response.setHeader("Retry-After", Long.toString(Math.max(1, (window.startedAt + WINDOW_MILLIS - now + 999) / 1000)));
            response.setHeader("Cache-Control", "no-store");
            response.setContentType("application/problem+json");
            response.getWriter().write("{\"title\":\"Rate limit exceeded\",\"status\":429,\"detail\":\"Too many requests. Retry after the indicated interval.\"}");
            return;
        }

        response.setHeader("X-RateLimit-Limit", Integer.toString(limit));
        response.setHeader("X-RateLimit-Remaining", Integer.toString(Math.max(0, limit - window.count())));
        chain.doFilter(request, response);
    }

    private synchronized Window windowFor(String key, long now) {
        Window current = windows.get(key);
        if (current != null && now - current.startedAt < WINDOW_MILLIS) return current;
        if (current != null) windows.remove(key, current);
        if (windows.size() >= properties.getMaxTrackedClients()) pruneExpired(now);
        if (windows.size() >= properties.getMaxTrackedClients()) return null;
        Window created = new Window(now);
        windows.put(key, created);
        return created;
    }

    private void pruneExpired(long now) {
        for (Map.Entry<String, Window> entry : windows.entrySet()) {
            if (now - entry.getValue().startedAt >= WINDOW_MILLIS) windows.remove(entry.getKey(), entry.getValue());
        }
    }

    private static final class Window {
        private final long startedAt;
        private int count;

        private Window(long startedAt) {
            this.startedAt = startedAt;
        }

        private synchronized boolean tryConsume(int limit) {
            if (count >= limit) return false;
            count++;
            return true;
        }

        private synchronized int count() {
            return count;
        }
    }
}
