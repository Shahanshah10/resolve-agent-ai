package com.shah.codeagent.issue.persistence;

import com.shah.codeagent.issue.domain.IssueReviewAuditEvent;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface IssueReviewAuditRepository extends MongoRepository<IssueReviewAuditEvent, String> {
    Optional<IssueReviewAuditEvent> findByIdempotencyKeyAndIssueId(String idempotencyKey, String issueId);

    List<IssueReviewAuditEvent> findByIssueIdOrderByOccurredAtDesc(String issueId);
}
