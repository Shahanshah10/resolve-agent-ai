package com.shah.codeagent.approval.persistence;

import com.shah.codeagent.approval.domain.ApprovalAuditEvent;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ApprovalAuditRepository extends MongoRepository<ApprovalAuditEvent, String> {
    boolean existsByApprovalRequestId(String approvalRequestId);
}
