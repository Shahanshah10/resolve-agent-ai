package com.shah.codeagent.issue.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import com.shah.codeagent.issue.domain.CodeIssue;

public interface CodeIssueRepository extends MongoRepository<CodeIssue, String> {
    Optional<CodeIssue> findByRepositoryIdAndSourceRevisionAndFilePathAndRuleIdAndFingerprint(
            String repositoryId, String sourceRevision, String filePath, String ruleId, String fingerprint);

    List<CodeIssue> findByRepositoryId(String repositoryId);

    Page<CodeIssue> findByRepositoryId(String repositoryId, Pageable pageable);

    Page<CodeIssue> findByRepositoryIdAndStatusNot(String repositoryId, String status, Pageable pageable);

    Page<CodeIssue> findByStatusNotOrStatusIsNull(String status, Pageable pageable);

    Page<CodeIssue> findByStatus(String status, Pageable pageable);
}
