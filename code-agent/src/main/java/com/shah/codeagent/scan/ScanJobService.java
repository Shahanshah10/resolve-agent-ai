package com.shah.codeagent.scan;

import java.time.Instant;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;

@Service
public class ScanJobService {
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
        if (existing.isPresent()) return existing.get();
        try {
            return jobs.save(new ScanJob(repositoryId, key, trigger, revisionHint, Instant.now()));
        } catch (DuplicateKeyException race) {
            return jobs.findByRepositoryIdAndIdempotencyKey(repositoryId, key).orElseThrow(() -> race);
        }
    }

    public static class ResourceNotFoundException extends RuntimeException {
        public ResourceNotFoundException(String message) {
            super(message);
        }
    }
}
