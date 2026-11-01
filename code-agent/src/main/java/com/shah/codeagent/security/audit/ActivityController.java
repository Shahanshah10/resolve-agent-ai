package com.shah.codeagent.security.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/activity")
public class ActivityController {
    private final SecurityAuditRepository events;

    public ActivityController(SecurityAuditRepository events) {
        this.events = events;
    }

    @GetMapping
    public Page<ActivityEventResponse> list(@RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "50") int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100),
                Sort.by(Sort.Direction.DESC, "occurredAt"));
        return events.findAllByOrderByOccurredAtDesc(pageable).map(ActivityEventResponse::from);
    }

    public record ActivityEventResponse(String id, String actor, String method, String path, int status,
                                        long durationMillis, String correlationId,
                                        java.time.Instant occurredAt) {
        static ActivityEventResponse from(SecurityAuditEvent event) {
            return new ActivityEventResponse(event.getId(), event.getUsername(), event.getMethod(), event.getPath(),
                    event.getStatus(), event.getDurationMillis(), event.getRequestId(), event.getOccurredAt());
        }
    }
}
