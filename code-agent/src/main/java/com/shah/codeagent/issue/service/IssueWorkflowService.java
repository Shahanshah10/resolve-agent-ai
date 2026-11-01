package com.shah.codeagent.issue.service;

import com.shah.codeagent.issue.domain.CodeIssue;
import com.shah.codeagent.issue.domain.IssueReviewAuditEvent;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.issue.persistence.IssueReviewAuditRepository;
import com.shah.codeagent.patch.domain.RepositoryPullRequest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class IssueWorkflowService {
    private static final Logger log = LoggerFactory.getLogger(IssueWorkflowService.class);
    private static final Set<String> REVIEW_DECISIONS = Set.of("INCLUDE", "EXCLUDE", "DEFER");
    private final CodeIssueRepository issues;
    private final IssueReviewAuditRepository reviewAudits;
    private final MongoTemplate mongoTemplate;

    public IssueWorkflowService(CodeIssueRepository issues, IssueReviewAuditRepository reviewAudits,
                                MongoTemplate mongoTemplate) {
        this.issues = issues;
        this.reviewAudits = reviewAudits;
        this.mongoTemplate = mongoTemplate;
    }

    public List<ReviewResult> review(String idempotencyKey, List<ReviewDecision> decisions, String reviewer) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 200)
            throw new IllegalArgumentException("A valid Idempotency-Key is required.");
        if (decisions == null || decisions.isEmpty() || decisions.size() > 100)
            throw new IllegalArgumentException("Submit between 1 and 100 issue decisions.");
        Set<String> uniqueIssues = new HashSet<>();
        for (ReviewDecision decision : decisions) {
            if (decision == null || decision.issueId() == null || decision.issueId().isBlank()
                    || !uniqueIssues.add(decision.issueId())) {
                throw new IllegalArgumentException("Issue decisions must contain unique, non-empty issue IDs.");
            }
            if (decision.decision() == null || !REVIEW_DECISIONS.contains(decision.decision()))
                throw new IllegalArgumentException("Decision must be INCLUDE, EXCLUDE, or DEFER.");
            if (decision.comment() != null && decision.comment().length() > 2000)
                throw new IllegalArgumentException("Review comments must not exceed 2000 characters.");
        }
        log.info("workflow_event action=issue_review outcome=started issueCount={} correlationId={}",
                decisions.size(), MDC.get("correlationId"));

        List<ReviewResult> results = new ArrayList<>();
        for (ReviewDecision decision : decisions) {
            IssueReviewAuditEvent prior = reviewAudits.findByIdempotencyKeyAndIssueId(idempotencyKey, decision.issueId())
                    .orElse(null);
            if (prior != null) {
                if (!prior.getDecision().equals(decision.decision())
                        || !java.util.Objects.equals(prior.getComment(), decision.comment())) {
                    throw new IllegalStateException("Idempotency-Key was already used with different issue decisions.");
                }
                if (prior.isApplied()) {
                    results.add(new ReviewResult(decision.issueId(), prior.getDecision(), "APPLIED", null));
                    continue;
                }
                if (prior.isRejected()) {
                    results.add(new ReviewResult(decision.issueId(), prior.getDecision(), "REJECTED", prior.getOutcome()));
                    continue;
                }
            }

            CodeIssue issue = issues.findById(decision.issueId()).orElse(null);
            if (issue == null) {
                results.add(new ReviewResult(decision.issueId(), decision.decision(), "REJECTED", "Issue not found."));
                continue;
            }
            if ("MERGED".equals(issue.getStatus())) {
                results.add(new ReviewResult(decision.issueId(), decision.decision(), "REJECTED", "Merged issues cannot be reviewed."));
                continue;
            }

            Instant now = Instant.now();
            IssueReviewAuditEvent event = prior;
            if (event == null) {
                event = new IssueReviewAuditEvent(idempotencyKey, issue.getId(), issue.getRepositoryId(),
                        decision.decision(), decision.comment(), reviewer, now);
                try {
                    event = reviewAudits.save(event);
                } catch (DuplicateKeyException duplicate) {
                    event = reviewAudits.findByIdempotencyKeyAndIssueId(idempotencyKey, issue.getId())
                            .orElseThrow(() -> duplicate);
                    if (!event.getDecision().equals(decision.decision())
                            || !java.util.Objects.equals(event.getComment(), decision.comment())) {
                        throw new IllegalStateException("Idempotency-Key was concurrently used with different decisions.");
                    }
                    if (event.isApplied()) {
                        results.add(new ReviewResult(issue.getId(), event.getDecision(), "APPLIED", null));
                        continue;
                    }
                    if (event.isRejected()) {
                        results.add(new ReviewResult(issue.getId(), event.getDecision(), "REJECTED", event.getOutcome()));
                        continue;
                    }
                }
            }
            Query query = Query.query(Criteria.where("_id").is(issue.getId())
                    .and("status").ne("MERGED").and("pullRequestId").is(null));
            Update update = new Update().set("reviewDecision", decision.decision())
                    .set("reviewComment", decision.comment()).set("reviewedBy", reviewer)
                    .set("reviewedAt", now).set("reviewBatchId", idempotencyKey);
            CodeIssue updated = mongoTemplate.findAndModify(query, update,
                    FindAndModifyOptions.options().returnNew(true), CodeIssue.class);
            if (updated == null) {
                event.rejected("Issue is locked by a pull request or changed during review.");
                reviewAudits.save(event);
                results.add(new ReviewResult(decision.issueId(), decision.decision(), "REJECTED",
                        event.getOutcome()));
                continue;
            }
            event.applied();
            reviewAudits.save(event);
            results.add(new ReviewResult(issue.getId(), decision.decision(), "APPLIED", null));
        }
        for (ReviewResult result : results) {
            log.info("workflow_event action=issue_review issueId={} decision={} outcome={} correlationId={}",
                    result.issueId(), result.decision(), result.status(), MDC.get("correlationId"));
        }
        return List.copyOf(results);
    }

    public void requireEligibleForProposal(CodeIssue issue) {
        if (issue == null || "MERGED".equals(issue.getStatus()) || issue.isLocked())
            throw new IllegalStateException("Issue is locked or no longer active.");
        if (!"INCLUDE".equals(issue.getReviewDecision()))
            throw new IllegalStateException("Issue must be explicitly included by review before patch generation.");
    }

    public void lockIssues(RepositoryPullRequest pullRequest) {
        try {
            for (String issueId : pullRequest.getIssueIds()) {
                Query query = Query.query(Criteria.where("_id").is(issueId)
                        .and("repositoryId").is(pullRequest.getRepositoryId())
                        .and("status").ne("MERGED")
                        .and("reviewDecision").is("INCLUDE")
                        .and("pullRequestId").is(null));
                Update update = new Update().set("pullRequestId", pullRequest.getId())
                        .set("pullRequestStatus", "CREATING");
                CodeIssue issue = mongoTemplate.findAndModify(query, update,
                        FindAndModifyOptions.options().returnNew(true), CodeIssue.class);
                if (issue == null) {
                    throw new IllegalStateException("An issue is no longer included, active, or unlocked.");
                }
            }
        } catch (RuntimeException exception) {
            unlock(pullRequest.getId());
            throw exception;
        }
    }

    public void unlock(String pullRequestId) {
        Query query = Query.query(Criteria.where("pullRequestId").is(pullRequestId));
        Update update = new Update().unset("pullRequestId").unset("pullRequestNumber")
                .unset("pullRequestUrl").unset("pullRequestStatus");
        mongoTemplate.updateMulti(query, update, CodeIssue.class);
    }

    public void markPullRequestStatus(RepositoryPullRequest pullRequest, String status,
                                      String mergeCommitSha, Instant mergedAt) {
        Query query = Query.query(Criteria.where("pullRequestId").is(pullRequest.getId()));
        Update update = new Update().set("pullRequestStatus", status);
        update.set("pullRequestNumber", pullRequest.getNumber()).set("pullRequestUrl", pullRequest.getUrl());
        if ("MERGED".equals(status)) {
            update.set("status", "MERGED").set("mergeCommitSha", mergeCommitSha).set("mergedAt", mergedAt);
        }
        mongoTemplate.updateMulti(query, update, CodeIssue.class);
    }

    public List<CodeIssue> issuesForPullRequest(String pullRequestId) {
        return mongoTemplate.find(Query.query(Criteria.where("pullRequestId").is(pullRequestId)), CodeIssue.class);
    }

    public record ReviewDecision(String issueId, String decision, String comment) {
    }

    public record ReviewResult(String issueId, String decision, String status, String error) {
    }
}
