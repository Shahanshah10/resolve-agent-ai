package com.shah.codeagent.patch.persistence;

import com.shah.codeagent.patch.domain.PatchValidationJob;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface PatchValidationJobRepository extends MongoRepository<PatchValidationJob, String> {
    Optional<PatchValidationJob> findFirstByProposalIdAndStatusInOrderByCreatedAtDesc(String proposalId, java.util.Collection<String> statuses);
}
