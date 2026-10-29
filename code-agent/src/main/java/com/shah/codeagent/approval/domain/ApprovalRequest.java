package com.shah.codeagent.approval.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("approval_requests")
@CompoundIndex(name = "proposal_reviewer_unique", def = "{'proposalId':1,'reviewerUsername':1}", unique = true)
public class ApprovalRequest {
    @Id
    private String id;
    private String proposalId;
    private String reviewerUsername;
    private String reviewerEmail;
    private String tokenHash;
    private String patchHash;
    @Indexed(name = "expiresAt")
    private Instant expiresAt;
    private String status;
    private ApprovalDecision decision;
    private Instant createdAt;
    private Instant usedAt;
    private Instant decidedAt;
    private String decisionComment;
    @Version
    private Long version;

    public ApprovalRequest() {
    }

    public ApprovalRequest(String proposalId, String reviewerUsername, String reviewerEmail, String tokenHash,
                           String patchHash, Instant expiresAt, Instant now) {
        this.proposalId = proposalId;
        this.reviewerUsername = reviewerUsername;
        this.reviewerEmail = reviewerEmail;
        this.tokenHash = tokenHash;
        this.patchHash = patchHash;
        this.expiresAt = expiresAt;
        this.status = "PENDING";
        this.createdAt = now;
    }

    public String getId() {
        return id;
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

    public String getTokenHash() {
        return tokenHash;
    }

    public String getPatchHash() {
        return patchHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public String getStatus() {
        return status;
    }

    public ApprovalDecision getDecision() {
        return decision;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getDecisionComment() {
        return decisionComment;
    }

    public Long getVersion() {
        return version;
    }

    public void decide(ApprovalDecision decision, String comment, Instant now) {
        this.decision = decision;
        this.status = "DECIDED";
        this.usedAt = now;
        this.decidedAt = now;
        this.decisionComment = comment;
    }
}
