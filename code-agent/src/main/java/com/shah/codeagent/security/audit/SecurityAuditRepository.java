package com.shah.codeagent.security.audit;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface SecurityAuditRepository extends MongoRepository<SecurityAuditEvent, String> {}
