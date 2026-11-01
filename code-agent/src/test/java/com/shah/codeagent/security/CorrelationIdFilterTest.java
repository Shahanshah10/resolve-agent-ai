package com.shah.codeagent.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CorrelationIdFilterTest {
    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void preservesSafeClientCorrelationIdAndClearsMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Correlation-ID", "dashboard_12-abc");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> assertEquals("dashboard_12-abc", MDC.get("correlationId"));

        filter.doFilter(request, response, chain);

        assertEquals("dashboard_12-abc", response.getHeader("X-Correlation-ID"));
        assertEquals("dashboard_12-abc", response.getHeader("X-Request-Id"));
        assertNull(MDC.get("correlationId"));
    }

    @Test
    void replacesInvalidCorrelationIdWithSafeGeneratedId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Correlation-ID", "unsafe\nvalue");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> { });

        String correlationId = response.getHeader("X-Correlation-ID");
        assertNotEquals("unsafe\nvalue", correlationId);
        assertEquals(36, correlationId.length());
    }
}
