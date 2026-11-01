package com.shah.codeagent.security.audit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

/** Records mutating requests and failures without capturing bodies, query strings, tokens or headers. */
public class SecurityAuditFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(SecurityAuditFilter.class);
    private final SecurityAuditRepository repository;

    public SecurityAuditFilter(SecurityAuditRepository repository) { this.repository = repository; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long started = System.nanoTime();
        Object correlationIdAttribute = request.getAttribute(
                com.shah.codeagent.security.CorrelationIdFilter.REQUEST_ATTRIBUTE);
        String requestId = correlationIdAttribute instanceof String value ? value : UUID.randomUUID().toString();
        response.setHeader("X-Request-Id", requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            long duration = Math.max(0, (System.nanoTime() - started) / 1_000_000L);
            int status = response.getStatus();
            String method = request.getMethod();
            String path = request.getRequestURI(); // intentionally omit query string
            if (path.startsWith("/api/")) {
                log.info("api_request method={} path={} status={} durationMs={} outcome={} correlationId={}",
                        method, path, status, duration, status >= 400 ? "failed" : "completed", requestId);
            }
            if (status >= 400 || !("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method))) {
                Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
                String username = authentication == null || !authentication.isAuthenticated()
                        ? "anonymous" : authentication.getName();
                String address = request.getRemoteAddr(); // never trust forwarded headers unless a trusted proxy is configured
                try {
                    repository.save(new SecurityAuditEvent(Instant.now(), username, method, path, status,
                            address, duration, requestId));
                } catch (RuntimeException ex) {
                    // Audit storage failure must be observable, but should not mask the original response.
                    log.error("Could not persist security audit event requestId={} status={}", requestId, status);
                }
                log.info("security_audit action=request user={} method={} path={} status={} durationMs={} correlationId={}",
                        username, method, path, status, duration, requestId);
            }
        }
    }
}
