package com.shah.codeagent.scan;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("scan_jobs")
@CompoundIndexes({
        @CompoundIndex(name = "scan_idempotency_unique", def = "{'repositoryId':1,'idempotencyKey':1}", unique = true),
        @CompoundIndex(name = "scan_job_pending_idx", def = "{'status':1,'retryAfter':1,'createdAt':1}"),
        @CompoundIndex(name = "scan_job_expired_lease_idx", def = "{'status':1,'lockedUntil':1}")
})
public class ScanJob {
    @Id
    private String id;
    private String repositoryId;
    private String idempotencyKey;
    private String trigger;
    private String revisionHint;
    private ScanJobStatus status;
    private int attempts;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant lockedUntil;
    private Instant retryAfter;
    private String workerId;
    private String errorCode;
    private String errorMessage;
    private String scanId;
    private String correlationId;
    @Version
    private Long version;

    public ScanJob() {
    }

    public ScanJob(String repositoryId, String idempotencyKey, String trigger, String revisionHint, Instant now) {
        this.repositoryId = repositoryId;
        this.idempotencyKey = idempotencyKey;
        this.trigger = trigger;
        this.revisionHint = revisionHint;
        this.status = ScanJobStatus.PENDING;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public String getId() {
        return id;
    }

    public String getRepositoryId() {
        return repositoryId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getTrigger() {
        return trigger;
    }

    public String getRevisionHint() {
        return revisionHint;
    }

    public ScanJobStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public Instant getRetryAfter() {
        return retryAfter;
    }

    public String getWorkerId() {
        return workerId;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getScanId() {
        return scanId;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public void setCorrelationId(String correlationId) {
        this.correlationId = correlationId;
    }

    public Long getVersion() {
        return version;
    }

    public void setRetry(Instant retryAfter) {
        this.status = ScanJobStatus.PENDING;
        this.retryAfter = retryAfter;
        this.updatedAt = Instant.now();
        this.lockedUntil = null;
        this.workerId = null;
    }

    public void markCompleted(String scanId) {
        this.status = ScanJobStatus.COMPLETED;
        this.scanId = scanId;
        this.retryAfter = null;
        this.updatedAt = Instant.now();
        this.lockedUntil = null;
        this.workerId = null;
    }

    public void markFailed(String code, String message) {
        this.status = ScanJobStatus.FAILED;
        this.errorCode = code;
        this.errorMessage = message;
        this.updatedAt = Instant.now();
        this.lockedUntil = null;
        this.workerId = null;
    }
}
