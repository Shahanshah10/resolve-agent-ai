package com.shah.codeagent.repository.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;
import com.shah.codeagent.repository.domain.RepositoryRegistration;

public interface RepositoryRegistrationRepository extends MongoRepository<RepositoryRegistration, String> {
    Optional<RepositoryRegistration> findByCanonicalUrl(String canonicalUrl);

    List<RepositoryRegistration> findByActiveTrue();
}
