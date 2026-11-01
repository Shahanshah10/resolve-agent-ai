package com.shah.codeagent.security.audit;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface SecurityAuditRepository extends MongoRepository<SecurityAuditEvent, String> {
    Page<SecurityAuditEvent> findAllByOrderByOccurredAtDesc(Pageable pageable);
}
