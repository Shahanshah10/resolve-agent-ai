package com.shah.codeagent.approval.persistence;

import com.shah.codeagent.approval.domain.ApprovalRequest;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ApprovalRequestRepository extends MongoRepository<ApprovalRequest, String> {
    List<ApprovalRequest> findByProposalId(String proposalId);

    Optional<ApprovalRequest> findByProposalIdAndReviewerUsername(String proposalId, String reviewerUsername);
}
