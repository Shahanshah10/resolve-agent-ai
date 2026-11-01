package com.shah.codeagent.scan;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface RepositoryScanRepository extends MongoRepository<RepositoryScan, String> {
    List<RepositoryScan> findByRepositoryIdOrderByStartedAtDesc(String repositoryId);
}
