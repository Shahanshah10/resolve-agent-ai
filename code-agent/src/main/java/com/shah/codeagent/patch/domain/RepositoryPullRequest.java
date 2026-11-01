package com.shah.codeagent.patch.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Document("repository_pull_requests")
@CompoundIndex(name = "repository_pull_request_key_unique", def = "{'idempotencyKey':1}", unique = true)
public class RepositoryPullRequest {
    @Id
    private String id;
    @Indexed
    private String repositoryId;
    private List<String> issueIds;
    private List<String> proposalIds;
    private String status;
    private Integer number;
    private String url;
    private String mergeCommitSha;
    private Instant mergedAt;
    private String idempotencyKey;
    private String validationJobId;
    private String createdBy;
    private String releasedBy;
    private String failureMessage;
    private String testStatus;
    private Integer testExitCode;
    private Boolean testTimedOut;
    private Instant createdAt;
    private Instant updatedAt;

    public RepositoryPullRequest() {
    }

    public RepositoryPullRequest(String repositoryId, List<String> issueIds, List<String> proposalIds,
                                 String idempotencyKey, String createdBy, Instant now) {
        this.id = UUID.randomUUID().toString();
        this.repositoryId = repositoryId;
        this.issueIds = List.copyOf(issueIds);
        this.proposalIds = List.copyOf(proposalIds);
        this.idempotencyKey = idempotencyKey;
        this.createdBy = createdBy;
        this.status = "CREATING";
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void opened(int number, String url, Instant now) {
        this.number = number;
        this.url = url;
        this.status = "OPEN";
        this.updatedAt = now;
    }

    public void recordTests(Boolean passed, Integer exitCode, Boolean timedOut) {
        this.testExitCode = exitCode;
        this.testTimedOut = timedOut;
        this.testStatus = Boolean.TRUE.equals(timedOut) ? "TIMED_OUT"
                : Boolean.TRUE.equals(passed) ? "PASSED" : passed == null ? "NOT_RUN" : "FAILED";
    }

    public void setValidationJobId(String validationJobId) {
        this.validationJobId = validationJobId;
    }

    public void closed(Instant now) {
        this.status = "CLOSED";
        this.updatedAt = now;
    }

    public void merged(String commitSha, Instant mergedAt, Instant now) {
        this.status = "MERGED";
        this.mergeCommitSha = commitSha;
        this.mergedAt = mergedAt;
        this.updatedAt = now;
    }

    public void failed(String message, Instant now) {
        this.status = "FAILED";
        this.failureMessage = message == null ? "Pull request creation failed." :
                message.substring(0, Math.min(500, message.length()));
        this.updatedAt = now;
    }

    public void release(String reviewer, Instant now) {
        this.status = "RELEASED";
        this.releasedBy = reviewer;
        this.updatedAt = now;
    }

    public String getId() { return id; }
    public String getRepositoryId() { return repositoryId; }
    public List<String> getIssueIds() { return issueIds; }
    public List<String> getProposalIds() { return proposalIds; }
    public String getStatus() { return status; }
    public Integer getNumber() { return number; }
    public String getUrl() { return url; }
    public String getMergeCommitSha() { return mergeCommitSha; }
    public Instant getMergedAt() { return mergedAt; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getValidationJobId() { return validationJobId; }
    public String getCreatedBy() { return createdBy; }
    public String getReleasedBy() { return releasedBy; }
    public String getFailureMessage() { return failureMessage; }
    public String getTestStatus() { return testStatus; }
    public Integer getTestExitCode() { return testExitCode; }
    public Boolean getTestTimedOut() { return testTimedOut; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
