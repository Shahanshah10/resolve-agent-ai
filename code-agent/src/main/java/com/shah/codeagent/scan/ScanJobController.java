package com.shah.codeagent.scan;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/scans")
public class ScanJobController {
    private final ScanJobRepository jobs;

    public ScanJobController(ScanJobRepository jobs) {
        this.jobs = jobs;
    }

    @GetMapping("/{jobId}")
    public ScanJob get(@PathVariable String jobId) {
        return jobs.findById(jobId).orElseThrow(ScanNotFoundException::new);
    }

    public static class ScanNotFoundException extends RuntimeException {
    }
}
