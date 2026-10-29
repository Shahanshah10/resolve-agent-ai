package com.shah.codeagent.approval.api;

import com.shah.codeagent.approval.domain.ApprovalDecision;
import com.shah.codeagent.approval.domain.ApprovalRequest;

import java.time.Instant;

public record ApprovalResponse(String approvalId, String proposalId, String reviewerUsername, String status,
                               ApprovalDecision decision, String patchHash, Instant expiresAt, Instant decidedAt) {
    public static ApprovalResponse from(ApprovalRequest a) {
        return new ApprovalResponse(a.getId(), a.getProposalId(), a.getReviewerUsername(), a.getStatus(),
                a.getDecision(), a.getPatchHash(), a.getExpiresAt(), a.getDecidedAt());
    }
}
