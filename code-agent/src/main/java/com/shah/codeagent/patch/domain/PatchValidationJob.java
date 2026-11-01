package com.shah.codeagent.patch.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("patch_validation_jobs")
public class PatchValidationJob {
    @Id
    private String id;
    @Indexed(name = "patch_jobs_proposal_idx")
    private String proposalId;
    @Indexed(name = "patch_jobs_status_idx")
    private String status;
    private String approvedPatchHash;
    private String branchName;
    private String pullRequestUrl;
    private Integer pullRequestNumber;
    private Boolean testsPassed;
    private Integer testExitCode;
    private Boolean testTimedOut;
    private String failureCode;
    private String failureMessage;
    private String requestedBy;
    private Instant createdAt;
    private Instant startedAt;
    private Instant finishedAt;
    private int attempts;
    @Version
    private Long version;

    public PatchValidationJob() {
    }

    public PatchValidationJob(String proposalId, String approvedPatchHash, String requestedBy, Instant now) {
        this.proposalId = proposalId;
        this.approvedPatchHash = approvedPatchHash;
        this.requestedBy = requestedBy;
        this.createdAt = now;
        this.status = "QUEUED";
    }

    public void start(Instant now) {
        this.status = "VALIDATING";
        this.startedAt = now;
        this.attempts++;
        this.failureCode = null;
        this.failureMessage = null;
    }

    public void passed(String branch, String prUrl, Instant now) {
        passed(branch, null, prUrl, now);
    }

    public void passed(String branch, Integer prNumber, String prUrl, Instant now) {
        this.status = "PULL_REQUEST_CREATED";
        this.branchName = branch;
        this.pullRequestNumber = prNumber;
        this.pullRequestUrl = prUrl;
        this.finishedAt = now;
    }

    public void failed(String code, String message, Instant now) {
        this.status = "FAILED";
        this.failureCode = code;
        this.failureMessage = safe(message);
        this.finishedAt = now;
    }

    public void recordTestResult(boolean passed, int exitCode, boolean timedOut) {
        this.testsPassed = passed;
        this.testExitCode = exitCode;
        this.testTimedOut = timedOut;
    }

    private static String safe(String value) {
        if (value == null) return "Unspecified failure";
        return value.length() > 500 ? value.substring(0, 500) : value;
    }

    public String getId() {
        return id;
    }

    public String getProposalId() {
        return proposalId;
    }

    public String getStatus() {
        return status;
    }

    public String getApprovedPatchHash() {
        return approvedPatchHash;
    }

    public String getBranchName() {
        return branchName;
    }

    public String getPullRequestUrl() {
        return pullRequestUrl;
    }

    public Integer getPullRequestNumber() {
        return pullRequestNumber;
    }

    public Boolean getTestsPassed() {
        return testsPassed;
    }

    public Integer getTestExitCode() {
        return testExitCode;
    }

    public Boolean getTestTimedOut() {
        return testTimedOut;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public String getFailureMessage() {
        return failureMessage;
    }

    public String getRequestedBy() {
        return requestedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public int getAttempts() {
        return attempts;
    }
}
