package com.shah.codeagent.patch.persistence;

import com.shah.codeagent.patch.domain.RepositoryPullRequest;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RepositoryPullRequestRepository extends MongoRepository<RepositoryPullRequest, String> {
    Optional<RepositoryPullRequest> findByIdempotencyKey(String idempotencyKey);

    Optional<RepositoryPullRequest> findByRepositoryIdAndNumber(String repositoryId, Integer number);

    List<RepositoryPullRequest> findByStatusInAndNumberIsNotNull(List<String> statuses);

    List<RepositoryPullRequest> findByRepositoryIdOrderByCreatedAtDesc(String repositoryId);
}
