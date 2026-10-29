package com.shah.codeagent.security.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimitFilterTest {
    @Test
    void rejectsRequestsAfterPerClientWindowLimit() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setRequestsPerMinute(1);
        RateLimitFilter filter = new RateLimitFilter(properties,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));

        MockHttpServletRequest first = request("/api/v1/issues");
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        filter.doFilter(first, firstResponse, new MockFilterChain());
        assertEquals(200, firstResponse.getStatus());
        assertEquals("0", firstResponse.getHeader("X-RateLimit-Remaining"));

        MockHttpServletRequest second = request("/api/v1/issues");
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        filter.doFilter(second, secondResponse, new MockFilterChain());
        assertEquals(429, secondResponse.getStatus());
        assertEquals("60", secondResponse.getHeader("Retry-After"));
    }

    @Test
    void usesSeparateQuotaForGitHubWebhook() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setRequestsPerMinute(1);
        properties.setWebhookRequestsPerMinute(2);
        RateLimitFilter filter = new RateLimitFilter(properties,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));

        for (int i = 0; i < 2; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(request("/api/v1/webhooks/github"), response, new MockFilterChain());
            assertEquals(200, response.getStatus());
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("/api/v1/webhooks/github"), response, new MockFilterChain());
        assertEquals(429, response.getStatus());
    }

    @Test
    void returnsCapacityProblemWhenAllTrackedWindowsAreStillActive() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setMaxTrackedClients(1);
        RateLimitFilter filter = new RateLimitFilter(properties,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
        MockHttpServletResponse first = new MockHttpServletResponse();
        filter.doFilter(request("/api/v1/issues"), first, new MockFilterChain());
        MockHttpServletRequest otherClient = request("/api/v1/issues");
        otherClient.setRemoteAddr("192.0.2.11");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(otherClient, response, new MockFilterChain());

        assertEquals(429, response.getStatus());
        assertEquals("60", response.getHeader("Retry-After"));
        assertTrue(response.getContentAsString().contains("capacity reached"));
    }

    @Test
    void expiresWindowsAndAllowsARequestFromANewClient() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setMaxTrackedClients(1);
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        RateLimitFilter filter = new RateLimitFilter(properties, clock);
        MockHttpServletResponse first = new MockHttpServletResponse();
        filter.doFilter(request("/api/v1/issues"), first, new MockFilterChain());
        clock.advanceMillis(60_000);
        MockHttpServletRequest otherClient = request("/api/v1/issues");
        otherClient.setRemoteAddr("192.0.2.11");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(otherClient, response, new MockFilterChain());

        assertEquals(200, response.getStatus());
    }

    private static MockHttpServletRequest request(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setRemoteAddr("192.0.2.10");
        return request;
    }

    private static final class MutableClock extends Clock {
        private Instant instant;
        private MutableClock(Instant instant) { this.instant = instant; }
        private void advanceMillis(long milliseconds) { instant = instant.plusMillis(milliseconds); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
    }
}
