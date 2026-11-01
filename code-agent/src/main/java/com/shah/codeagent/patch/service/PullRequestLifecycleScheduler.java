package com.shah.codeagent.patch.service;

import com.shah.codeagent.issue.service.IssueWorkflowService;
import com.shah.codeagent.patch.domain.RepositoryPullRequest;
import com.shah.codeagent.patch.git.GitHubPullRequestClient;
import com.shah.codeagent.patch.persistence.RepositoryPullRequestRepository;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
public class PullRequestLifecycleScheduler {
    private static final Logger log = LoggerFactory.getLogger(PullRequestLifecycleScheduler.class);
    private static final List<String> RECONCILABLE_STATUSES = List.of("OPEN", "CLOSED");

    private final RepositoryPullRequestRepository pullRequests;
    private final RepositoryRegistrationRepository repositories;
    private final GitHubPullRequestClient github;
    private final IssueWorkflowService issueWorkflow;

    public PullRequestLifecycleScheduler(RepositoryPullRequestRepository pullRequests,
                                         RepositoryRegistrationRepository repositories,
                                         GitHubPullRequestClient github,
                                         IssueWorkflowService issueWorkflow) {
        this.pullRequests = pullRequests;
        this.repositories = repositories;
        this.github = github;
        this.issueWorkflow = issueWorkflow;
    }

    @Scheduled(fixedDelayString = "${code-agent.pull-requests.reconciliation-delay-ms:60000}")
    public void reconcilePullRequests() {
        List<RepositoryPullRequest> pending = pullRequests.findByStatusInAndNumberIsNotNull(RECONCILABLE_STATUSES);
        int updated = 0;
        int failed = 0;

        for (RepositoryPullRequest managed : pending) {
            try {
                if (reconcile(managed)) {
                    updated++;
                }
            } catch (RuntimeException exception) {
                failed++;
                log.warn("workflow_event action=pull_request_reconciliation outcome=failed "
                                + "pullRequestId={} failureType={}",
                        managed.getId(), exception.getClass().getSimpleName());
            }
        }

        if (!pending.isEmpty()) {
            log.info("workflow_event action=pull_request_reconciliation outcome=completed "
                            + "checkedCount={} updatedCount={} failedCount={}",
                    pending.size(), updated, failed);
        }
    }

    private boolean reconcile(RepositoryPullRequest managed) {
        var registration = repositories.findById(managed.getRepositoryId())
                .orElseThrow(() -> new IllegalStateException("Pull request repository registration was not found."));
        if (registration.getOwner() == null || registration.getName() == null
                || managed.getNumber() == null) {
            throw new IllegalStateException("Pull request repository or number is incomplete.");
        }

        GitHubPullRequestClient.PullRequestStatus remote = github.getPullRequestStatus(
                registration.getOwner(), registration.getName(), managed.getNumber());
        if (remote.merged()) {
            if ("MERGED".equals(managed.getStatus())) {
                return false;
            }
            Instant now = Instant.now();
            managed.merged(remote.mergeCommitSha(), remote.mergedAt(), now);
            RepositoryPullRequest saved = pullRequests.save(managed);
            issueWorkflow.markPullRequestStatus(saved, "MERGED", remote.mergeCommitSha(), remote.mergedAt());
            log.info("workflow_event action=pull_request_reconciliation outcome=merged "
                            + "pullRequestId={} repositoryId={} number={}",
                    saved.getId(), saved.getRepositoryId(), saved.getNumber());
            return true;
        }

        if (remote.state().equals(managed.getStatus())) {
            return false;
        }

        Instant now = Instant.now();
        if ("OPEN".equals(remote.state())) {
            managed.opened(managed.getNumber(), managed.getUrl(), now);
        } else {
            managed.closed(now);
        }
        RepositoryPullRequest saved = pullRequests.save(managed);
        issueWorkflow.markPullRequestStatus(saved, remote.state(), null, null);
        return true;
    }
}
