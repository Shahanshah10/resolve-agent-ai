package com.shah.codeagent.approval.persistence;

import com.shah.codeagent.approval.domain.PatchProposal;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.Optional;

public interface PatchProposalRepository extends MongoRepository<PatchProposal, String> {
    Optional<PatchProposal> findFirstByIssueIdAndSourceRevisionAndStatusInOrderByCreatedAtDesc(
            String issueId, String sourceRevision, Collection<String> statuses);
}
