package com.shah.codeagent.scan;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("repository_scans")
public class RepositoryScan {
    @Id
    private String id;
    @Indexed(name = "repository_scans_repository_idx")
    private String repositoryId;
    private String jobId;
    private String revision;
    private String branch;
    private String status;
    private int findingsDiscovered;
    private Instant startedAt;
    private Instant completedAt;
    private String failureCode;

    public RepositoryScan() {
    }

    public RepositoryScan(String repositoryId, String jobId, Instant startedAt) {
        this.repositoryId = repositoryId;
        this.jobId = jobId;
        this.startedAt = startedAt;
        this.status = "RUNNING";
    }

    public String getId() {
        return id;
    }

    public String getRepositoryId() {
        return repositoryId;
    }

    public String getJobId() {
        return jobId;
    }

    public String getRevision() {
        return revision;
    }

    public String getBranch() {
        return branch;
    }

    public String getStatus() {
        return status;
    }

    public int getFindingsDiscovered() {
        return findingsDiscovered;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public void complete(String revision, String branch, int count, Instant now) {
        this.revision = revision;
        this.branch = branch;
        this.findingsDiscovered = count;
        this.status = "COMPLETED";
        this.completedAt = now;
    }

    public void fail(String code, Instant now) {
        this.status = "FAILED";
        this.failureCode = code;
        this.completedAt = now;
    }
}
