package com.shah.codeagent.security.audit;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActivityControllerTest {
    @Test
    void returnsSanitizedNewestActivityWithBoundedPagination() {
        SecurityAuditRepository events = mock(SecurityAuditRepository.class);
        SecurityAuditEvent event = new SecurityAuditEvent(Instant.parse("2026-10-30T00:00:00Z"),
                "reviewer", "PUT", "/api/v1/issues/reviews", 200, "192.0.2.1", 23, "correlation-1");
        when(events.findAllByOrderByOccurredAtDesc(org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(event)));

        var result = new ActivityController(events).list(-1, 500);

        assertEquals(1, result.getContent().size());
        var item = result.getContent().getFirst();
        assertEquals("reviewer", item.actor());
        assertEquals("correlation-1", item.correlationId());
        assertEquals(23, item.durationMillis());
        verify(events).findAllByOrderByOccurredAtDesc(argThat(page ->
                page.getPageNumber() == 0 && page.getPageSize() == 100
                        && page.getSort().getOrderFor("occurredAt").isDescending()));
    }
}
