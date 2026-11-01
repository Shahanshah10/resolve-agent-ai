package com.shah.codeagent.scan;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface ScanJobRepository extends MongoRepository<ScanJob, String>, ScanJobClaimRepository {
    Optional<ScanJob> findByRepositoryIdAndIdempotencyKey(String repositoryId, String idempotencyKey);
}
