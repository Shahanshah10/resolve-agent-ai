package com.shah.codeagent.issue.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("issue_review_audit")
@CompoundIndex(name = "issue_review_request_unique", def = "{'idempotencyKey':1,'issueId':1}", unique = true)
public class IssueReviewAuditEvent {
    @Id
    private String id;
    private String idempotencyKey;
    private String issueId;
    private String repositoryId;
    private String decision;
    private String comment;
    private String reviewer;
    private Instant occurredAt;
    private String applicationStatus;
    private String outcome;

    public IssueReviewAuditEvent() {
    }

    public IssueReviewAuditEvent(String idempotencyKey, String issueId, String repositoryId,
                                 String decision, String comment, String reviewer, Instant occurredAt) {
        this.idempotencyKey = idempotencyKey;
        this.issueId = issueId;
        this.repositoryId = repositoryId;
        this.decision = decision;
        this.comment = comment;
        this.reviewer = reviewer;
        this.occurredAt = occurredAt;
    }

    public String getId() {
        return id;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getIssueId() {
        return issueId;
    }

    public String getRepositoryId() {
        return repositoryId;
    }

    public String getDecision() {
        return decision;
    }

    public String getComment() {
        return comment;
    }

    public String getReviewer() {
        return reviewer;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getApplicationStatus() {
        return applicationStatus;
    }

    public String getOutcome() {
        return outcome;
    }

    public void applied() {
        this.applicationStatus = "APPLIED";
        this.outcome = null;
    }

    public void rejected(String reason) {
        this.applicationStatus = "REJECTED";
        this.outcome = reason == null ? "Review decision was rejected." : reason;
    }

    public boolean isApplied() {
        return "APPLIED".equals(applicationStatus);
    }

    public boolean isRejected() {
        return "REJECTED".equals(applicationStatus);
    }
}
