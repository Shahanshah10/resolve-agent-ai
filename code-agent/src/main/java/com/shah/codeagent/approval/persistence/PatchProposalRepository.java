package com.shah.codeagent.approval.persistence;

import com.shah.codeagent.approval.domain.PatchProposal;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PatchProposalRepository extends MongoRepository<PatchProposal, String> {
}
