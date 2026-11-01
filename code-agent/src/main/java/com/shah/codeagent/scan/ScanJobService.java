package com.shah.codeagent.scan;

import java.time.Instant;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;

@Service
public class ScanJobService {
    private static final Logger log = LoggerFactory.getLogger(ScanJobService.class);
    private final ScanJobRepository jobs;
    private final RepositoryRegistrationRepository repositories;

    public ScanJobService(ScanJobRepository jobs, RepositoryRegistrationRepository repositories) {
        this.jobs = jobs;
        this.repositories = repositories;
    }

    public ScanJob enqueue(String repositoryId, String idempotencyKey, String trigger, String revisionHint) {
        var repository = repositories.findById(repositoryId).orElseThrow(() -> new ResourceNotFoundException("Repository not found."));
        if (!repository.isActive()) throw new IllegalStateException("Repository is inactive.");
        String key = idempotencyKey == null || idempotencyKey.isBlank() ? UUID.randomUUID().toString() : idempotencyKey.trim();
        if (key.length() > 200) throw new IllegalArgumentException("Idempotency-Key must be at most 200 characters.");
        var existing = jobs.findByRepositoryIdAndIdempotencyKey(repositoryId, key);
        if (existing.isPresent()) {
            log.info("workflow_event action=scan_enqueue outcome=idempotent repositoryId={} jobId={} correlationId={}",
                    repositoryId, existing.get().getId(), MDC.get("correlationId"));
            return existing.get();
        }
        try {
            ScanJob newJob = new ScanJob(repositoryId, key, trigger, revisionHint, Instant.now());
            String correlationId = MDC.get("correlationId");
            newJob.setCorrelationId(correlationId == null ? UUID.randomUUID().toString() : correlationId);
            ScanJob job = jobs.save(newJob);
            log.info("workflow_event action=scan_enqueue outcome=queued repositoryId={} jobId={} correlationId={}",
                    repositoryId, job.getId(), MDC.get("correlationId"));
            return job;
        } catch (DuplicateKeyException race) {
            ScanJob job = jobs.findByRepositoryIdAndIdempotencyKey(repositoryId, key).orElseThrow(() -> race);
            log.info("workflow_event action=scan_enqueue outcome=idempotent repositoryId={} jobId={} correlationId={}",
                    repositoryId, job.getId(), MDC.get("correlationId"));
            return job;
        }
    }

    public static class ResourceNotFoundException extends RuntimeException {
        public ResourceNotFoundException(String message) {
            super(message);
        }
    }
}
