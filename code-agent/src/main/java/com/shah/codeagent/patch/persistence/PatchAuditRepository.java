package com.shah.codeagent.patch.persistence;

import com.shah.codeagent.patch.domain.PatchAuditEvent;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PatchAuditRepository extends MongoRepository<PatchAuditEvent, String> {
}
