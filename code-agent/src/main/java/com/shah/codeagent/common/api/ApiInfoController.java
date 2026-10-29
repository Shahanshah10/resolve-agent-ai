package com.shah.codeagent.common.api;

import java.time.Instant;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ApiInfoController {

    @GetMapping("/info")
    public Map<String, Object> info() {
        return Map.of(
                "application", "CodeAgent AI",
                "status", "FOUNDATION_READY",
                "timestamp", Instant.now().toString(),
                "message", "Phase 1 bootstrap is running. Repository and AI workflows are not implemented yet."
        );
    }
}
