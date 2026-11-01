package com.shah.codeagent.patch.service;

import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.approval.persistence.PatchProposalRepository;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.issue.service.IssueWorkflowService;
import com.shah.codeagent.patch.domain.PatchValidationJob;
import com.shah.codeagent.patch.domain.RepositoryPullRequest;
import com.shah.codeagent.patch.persistence.RepositoryPullRequestRepository;
import com.shah.codeagent.patch.persistence.PatchValidationJobRepository;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
import com.shah.codeagent.repository.service.RepositoryRegistrationService;
import org.springframework.dao.DuplicateKeyException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
public class RepositoryPullRequestService {
    private static final Logger log = LoggerFactory.getLogger(RepositoryPullRequestService.class);
    private final RepositoryRegistrationRepository repositories;
    private final CodeIssueRepository issues;
    private final PatchProposalRepository proposals;
    private final RepositoryPullRequestRepository pullRequests;
    private final PatchValidationJobRepository validationJobs;
    private final IssueWorkflowService workflow;
    private final PatchPipelineService pipeline;

    public RepositoryPullRequestService(RepositoryRegistrationRepository repositories,
                                        CodeIssueRepository issues,
                                        PatchProposalRepository proposals,
                                        RepositoryPullRequestRepository pullRequests,
                                        PatchValidationJobRepository validationJobs,
                                        IssueWorkflowService workflow,
                                        PatchPipelineService pipeline) {
        this.repositories = repositories;
        this.issues = issues;
        this.proposals = proposals;
        this.pullRequests = pullRequests;
        this.validationJobs = validationJobs;
        this.workflow = workflow;
        this.pipeline = pipeline;
    }

    public RepositoryPullRequest create(String repositoryId, String idempotencyKey,
                                        List<String> proposalIds, String actor) {
        if (repositoryId == null || repositoryId.isBlank())
            throw new IllegalArgumentException("Repository ID is required.");
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 200)
            throw new IllegalArgumentException("A valid Idempotency-Key is required.");
        if (proposalIds == null || proposalIds.isEmpty() || proposalIds.size() > 100)
            throw new IllegalArgumentException("Select between 1 and 100 approved patches.");
        if (new HashSet<>(proposalIds).size() != proposalIds.size()
                || proposalIds.stream().anyMatch(id -> id == null || id.isBlank())) {
            throw new IllegalArgumentException("Proposal IDs must be unique and non-empty.");
        }
        log.info("workflow_event action=pull_request_creation outcome=started repositoryId={} proposalCount={} correlationId={}",
                repositoryId, proposalIds.size(), MDC.get("correlationId"));

        String requestKey = repositoryId + ":" + idempotencyKey;
        RepositoryPullRequest existing = pullRequests.findByIdempotencyKey(requestKey).orElse(null);
        if (existing != null) {
            if (!existing.getProposalIds().equals(proposalIds))
                throw new IllegalStateException("Idempotency-Key was already used for a different PR request.");
            recover(existing);
            return existing;
        }

        repositories.findById(repositoryId).filter(registration -> registration.isActive()
                        && registration.getOwner() != null && registration.getName() != null)
                .orElseThrow(() -> new RepositoryRegistrationService.RepositoryNotFoundException(
                        "Repository is missing or inactive."));

        List<PatchProposal> selectedProposals = new ArrayList<>();
        List<String> issueIds = new ArrayList<>();
        Set<String> uniqueIssues = new HashSet<>();
        for (String proposalId : proposalIds) {
            PatchProposal proposal = proposals.findById(proposalId)
                    .orElseThrow(() -> new IllegalArgumentException("A selected patch proposal was not found."));
            if (!repositoryId.equals(proposal.getRepositoryId()) || !"APPROVED".equals(proposal.getStatus())
                    || proposal.getIssueId() == null)
                throw new IllegalStateException("Every selected proposal must be approved and belong to this repository and an issue.");
            var issue = issues.findById(proposal.getIssueId())
                    .orElseThrow(() -> new IllegalStateException("A proposal's issue no longer exists."));
            if (!repositoryId.equals(issue.getRepositoryId())
                    || !Objects.equals(proposal.getSourceRevision(), issue.getSourceRevision())
                    || !"INCLUDE".equals(issue.getReviewDecision()) || issue.isLocked()
                    || "MERGED".equals(issue.getStatus()))
                throw new IllegalStateException("Every selected issue must remain active, included, and unlocked.");
            if (!uniqueIssues.add(issue.getId()))
                throw new IllegalArgumentException("Only one approved patch per issue can be included in a PR.");
            selectedProposals.add(proposal);
            issueIds.add(issue.getId());
        }

        RepositoryPullRequest request = new RepositoryPullRequest(repositoryId, issueIds, proposalIds,
                requestKey, actor, Instant.now());
        try {
            request = pullRequests.save(request);
        } catch (DuplicateKeyException duplicate) {
            RepositoryPullRequest concurrent = pullRequests.findByIdempotencyKey(requestKey).orElseThrow(() -> duplicate);
            if (!concurrent.getProposalIds().equals(proposalIds))
                throw new IllegalStateException("Idempotency-Key was concurrently used for a different PR request.");
            recover(concurrent);
            return concurrent;
        }

        try {
            workflow.lockIssues(request);
        } catch (RuntimeException exception) {
            log.warn("workflow_event action=pull_request_creation outcome=failed repositoryId={} failureType={} correlationId={}",
                    repositoryId, exception.getClass().getSimpleName(), MDC.get("correlationId"));
            request.failed(exception.getMessage(), Instant.now());
            pullRequests.save(request);
            workflow.unlock(request.getId());
            throw exception;
        }

        PatchValidationJob job;
        try {
            job = pipeline.validateAndPublishBatch(request, selectedProposals, actor);
        } catch (RuntimeException exception) {
            log.warn("workflow_event action=pull_request_creation outcome=failed repositoryId={} failureType={} correlationId={}",
                    repositoryId, exception.getClass().getSimpleName(), MDC.get("correlationId"));
            request.failed(exception.getMessage(), Instant.now());
            pullRequests.save(request);
            throw exception;
        }

        request.setValidationJobId(job.getId());
        request.recordTests(job.getTestsPassed(), job.getTestExitCode(), job.getTestTimedOut());
        if (!"PULL_REQUEST_CREATED".equals(job.getStatus())
                || job.getPullRequestNumber() == null || job.getPullRequestUrl() == null) {
            log.warn("workflow_event action=pull_request_creation outcome=failed repositoryId={} pullRequestId={} failureCode={} correlationId={}",
                    repositoryId, request.getId(), job.getFailureCode(), MDC.get("correlationId"));
            request.failed(job.getFailureMessage(), Instant.now());
            pullRequests.save(request);
            workflow.unlock(request.getId());
            return request;
        }
        request.opened(job.getPullRequestNumber(), job.getPullRequestUrl(), Instant.now());
        request = pullRequests.save(request);
        workflow.markPullRequestStatus(request, "OPEN", null, null);
        log.info("workflow_event action=pull_request_creation outcome=created repositoryId={} pullRequestId={} number={} correlationId={}",
                repositoryId, request.getId(), request.getNumber(), MDC.get("correlationId"));
        return request;
    }

    private void recover(RepositoryPullRequest request) {
        if ("OPEN".equals(request.getStatus())) {
            workflow.markPullRequestStatus(request, "OPEN", null, null);
            return;
        }
        if (!"CREATING".equals(request.getStatus())) return;
        var job = validationJobs.findFirstByProposalIdAndStatusInOrderByCreatedAtDesc(
                request.getId(), List.of("PULL_REQUEST_CREATED", "FAILED")).orElse(null);
        if (job == null) return;
        request.setValidationJobId(job.getId());
        request.recordTests(job.getTestsPassed(), job.getTestExitCode(), job.getTestTimedOut());
        if ("PULL_REQUEST_CREATED".equals(job.getStatus())
                && job.getPullRequestNumber() != null && job.getPullRequestUrl() != null) {
            request.opened(job.getPullRequestNumber(), job.getPullRequestUrl(), Instant.now());
            request = pullRequests.save(request);
            workflow.markPullRequestStatus(request, "OPEN", null, null);
        } else {
            request.failed(job.getFailureMessage(), Instant.now());
            pullRequests.save(request);
            workflow.unlock(request.getId());
        }
    }

    public RepositoryPullRequest release(String pullRequestId, String reviewer) {
        RepositoryPullRequest request = pullRequests.findById(pullRequestId)
                .orElseThrow(() -> new IllegalArgumentException("Pull request record not found."));
        if (!"CLOSED".equals(request.getStatus()) && !"FAILED".equals(request.getStatus()))
            throw new IllegalStateException("Only a closed or failed, unmerged pull request can be released.");
        request.release(reviewer, Instant.now());
        request = pullRequests.save(request);
        workflow.unlock(request.getId());
        return request;
    }

    public List<RepositoryPullRequest> history(String repositoryId) {
        return pullRequests.findByRepositoryIdOrderByCreatedAtDesc(repositoryId);
    }
}
