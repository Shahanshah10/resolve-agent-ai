package com.shah.codeagent.approval.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("approval_audit_events")
public class ApprovalAuditEvent {
    @Id
    private String id;
    @Indexed(unique = true, name = "approval_audit_once_unique")
    private String approvalRequestId;
    private String proposalId;
    private String reviewerUsername;
    private String reviewerEmail;
    private String patchHash;
    private ApprovalDecision decision;
    private String comment;
    private Instant occurredAt;

    public ApprovalAuditEvent() {
    }

    public ApprovalAuditEvent(String approvalRequestId, String proposalId, String reviewerUsername, String reviewerEmail,
                              String patchHash, ApprovalDecision decision, String comment, Instant occurredAt) {
        this.approvalRequestId = approvalRequestId;
        this.proposalId = proposalId;
        this.reviewerUsername = reviewerUsername;
        this.reviewerEmail = reviewerEmail;
        this.patchHash = patchHash;
        this.decision = decision;
        this.comment = comment;
        this.occurredAt = occurredAt;
    }

    public String getId() {
        return id;
    }

    public String getApprovalRequestId() {
        return approvalRequestId;
    }

    public String getProposalId() {
        return proposalId;
    }

    public String getReviewerUsername() {
        return reviewerUsername;
    }

    public String getReviewerEmail() {
        return reviewerEmail;
    }

    public String getPatchHash() {
        return patchHash;
    }

    public ApprovalDecision getDecision() {
        return decision;
    }

    public String getComment() {
        return comment;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
