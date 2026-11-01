package com.shah.codeagent.patch.service;

import com.shah.codeagent.issue.service.IssueWorkflowService;
import com.shah.codeagent.patch.domain.RepositoryPullRequest;
import com.shah.codeagent.patch.git.GitHubPullRequestClient;
import com.shah.codeagent.patch.persistence.RepositoryPullRequestRepository;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PullRequestLifecycleSchedulerTest {
    @Test
    void confirmedMergeUpdatesPullRequestHistoryAndOnlyItsIssues() {
        var pullRequests = mock(RepositoryPullRequestRepository.class);
        var repositories = mock(RepositoryRegistrationRepository.class);
        var github = mock(GitHubPullRequestClient.class);
        var issueWorkflow = mock(IssueWorkflowService.class);
        RepositoryRegistration registration = registration();
        RepositoryPullRequest managed = pullRequest();
        Instant mergedAt = Instant.parse("2026-10-30T12:00:00Z");
        when(pullRequests.findByStatusInAndNumberIsNotNull(List.of("OPEN", "CLOSED")))
                .thenReturn(List.of(managed));
        when(repositories.findById("repo-id")).thenReturn(Optional.of(registration));
        when(github.getPullRequestStatus("acme", "payments", 42))
                .thenReturn(new GitHubPullRequestClient.PullRequestStatus("CLOSED", true, "abc123", mergedAt));
        when(pullRequests.save(managed)).thenReturn(managed);

        new PullRequestLifecycleScheduler(pullRequests, repositories, github, issueWorkflow).reconcilePullRequests();

        assertEquals("MERGED", managed.getStatus());
        assertEquals("abc123", managed.getMergeCommitSha());
        assertEquals(mergedAt, managed.getMergedAt());
        verify(issueWorkflow).markPullRequestStatus(managed, "MERGED", "abc123", mergedAt);
    }

    @Test
    void closedButUnmergedPullRequestRemainsLocked() {
        var pullRequests = mock(RepositoryPullRequestRepository.class);
        var repositories = mock(RepositoryRegistrationRepository.class);
        var github = mock(GitHubPullRequestClient.class);
        var issueWorkflow = mock(IssueWorkflowService.class);
        RepositoryRegistration registration = registration();
        RepositoryPullRequest managed = pullRequest();
        managed.closed(Instant.now());
        when(pullRequests.findByStatusInAndNumberIsNotNull(List.of("OPEN", "CLOSED")))
                .thenReturn(List.of(managed));
        when(repositories.findById("repo-id")).thenReturn(Optional.of(registration));
        when(github.getPullRequestStatus("acme", "payments", 42))
                .thenReturn(new GitHubPullRequestClient.PullRequestStatus("CLOSED", false, "", null));

        new PullRequestLifecycleScheduler(pullRequests, repositories, github, issueWorkflow).reconcilePullRequests();

        verify(pullRequests, never()).save(any(RepositoryPullRequest.class));
        verify(issueWorkflow, never()).unlock(any());
        verify(issueWorkflow, never()).markPullRequestStatus(any(), eq("MERGED"), any(), any());
    }

    @Test
    void reconcilesOtherPullRequestsAfterOneGithubFailure() {
        var pullRequests = mock(RepositoryPullRequestRepository.class);
        var repositories = mock(RepositoryRegistrationRepository.class);
        var github = mock(GitHubPullRequestClient.class);
        var issueWorkflow = mock(IssueWorkflowService.class);
        RepositoryRegistration registration = registration();
        RepositoryPullRequest first = pullRequest();
        RepositoryPullRequest second = pullRequest();
        when(pullRequests.findByStatusInAndNumberIsNotNull(List.of("OPEN", "CLOSED")))
                .thenReturn(List.of(first, second));
        when(repositories.findById("repo-id")).thenReturn(Optional.of(registration));
        when(github.getPullRequestStatus("acme", "payments", 42))
                .thenThrow(new IllegalStateException("unavailable"))
                .thenReturn(new GitHubPullRequestClient.PullRequestStatus(
                        "CLOSED", true, "abc123", Instant.parse("2026-10-30T12:00:00Z")));
        when(pullRequests.save(second)).thenReturn(second);

        new PullRequestLifecycleScheduler(pullRequests, repositories, github, issueWorkflow).reconcilePullRequests();

        verify(issueWorkflow).markPullRequestStatus(second, "MERGED", "abc123",
                Instant.parse("2026-10-30T12:00:00Z"));
    }

    private static RepositoryRegistration registration() {
        RepositoryRegistration registration = new RepositoryRegistration(
                "https://github.com/acme/payments", "acme", "payments", "main", true, null, Instant.now());
        registration.setId("repo-id");
        return registration;
    }

    private static RepositoryPullRequest pullRequest() {
        RepositoryPullRequest pullRequest = new RepositoryPullRequest(
                "repo-id", List.of("issue-1"), List.of("proposal-1"),
                "repo-id:key", "reviewer", Instant.now());
        pullRequest.opened(42, "https://github.com/acme/payments/pull/42", Instant.now());
        return pullRequest;
    }
}
