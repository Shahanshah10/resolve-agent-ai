package com.shah.codeagent.webhook;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import java.time.Instant;
import java.util.Optional;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
import com.shah.codeagent.scan.ScanJobService;
import com.shah.codeagent.webhook.domain.WebhookDelivery;
import com.shah.codeagent.webhook.persistence.WebhookDeliveryRepository;
import com.shah.codeagent.webhook.service.GitHubWebhookService;
import com.shah.codeagent.issue.service.IssueWorkflowService;
import com.shah.codeagent.patch.domain.RepositoryPullRequest;
import com.shah.codeagent.patch.persistence.RepositoryPullRequestRepository;

class GitHubWebhookServiceTests {
    @Test void closingUnmergedManagedPullRequestKeepsIssueLock() {
        var repositories = mock(RepositoryRegistrationRepository.class);
        var deliveries = mock(WebhookDeliveryRepository.class);
        var jobs = mock(ScanJobService.class);
        var pullRequests = mock(RepositoryPullRequestRepository.class);
        var issueWorkflow = mock(IssueWorkflowService.class);
        RepositoryRegistration registration = new RepositoryRegistration(
                "https://github.com/acme/payments", "acme", "payments", "main", true, null, Instant.now());
        registration.setId("repo-id");
        RepositoryPullRequest managed = new RepositoryPullRequest(
                "repo-id", java.util.List.of("issue-1"), java.util.List.of("proposal-1"),
                "repo-id:key", "reviewer", Instant.now());
        managed.opened(42, "https://github.com/acme/payments/pull/42", Instant.now());
        when(repositories.findByCanonicalUrl("https://github.com/acme/payments")).thenReturn(Optional.of(registration));
        when(deliveries.findByDeliveryId("close-42")).thenReturn(Optional.empty());
        when(deliveries.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(pullRequests.findByRepositoryIdAndNumber("repo-id", 42)).thenReturn(Optional.of(managed));
        var service = new GitHubWebhookService(
                tools.jackson.databind.json.JsonMapper.builder().build(), repositories, deliveries, jobs,
                pullRequests, issueWorkflow);

        byte[] body = """
                {"action":"closed","repository":{"html_url":"https://github.com/acme/payments"},
                 "pull_request":{"number":42,"merged":false}}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var result = service.accept("close-42", "pull_request", body);

        assertEquals("pull_request_lifecycle_updated", result.outcome());
        assertEquals("CLOSED", managed.getStatus());
        verify(issueWorkflow).markPullRequestStatus(managed, "CLOSED", null, null);
        verify(issueWorkflow, never()).unlock(anyString());
    }

    @Test void mergeWebhookArchivesOnlyAssociatedIssues() {
        var repositories = mock(RepositoryRegistrationRepository.class);
        var deliveries = mock(WebhookDeliveryRepository.class);
        var jobs = mock(ScanJobService.class);
        var pullRequests = mock(RepositoryPullRequestRepository.class);
        var issueWorkflow = mock(IssueWorkflowService.class);
        RepositoryRegistration registration = new RepositoryRegistration(
                "https://github.com/acme/payments", "acme", "payments", "main", true, null, Instant.now());
        registration.setId("repo-id");
        RepositoryPullRequest managed = new RepositoryPullRequest(
                "repo-id", java.util.List.of("issue-1"), java.util.List.of("proposal-1"),
                "repo-id:key", "reviewer", Instant.now());
        managed.opened(42, "https://github.com/acme/payments/pull/42", Instant.now());
        when(repositories.findByCanonicalUrl("https://github.com/acme/payments")).thenReturn(Optional.of(registration));
        when(deliveries.findByDeliveryId("merge-42")).thenReturn(Optional.empty());
        when(deliveries.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(pullRequests.findByRepositoryIdAndNumber("repo-id", 42)).thenReturn(Optional.of(managed));
        var service = new GitHubWebhookService(
                tools.jackson.databind.json.JsonMapper.builder().build(), repositories, deliveries, jobs,
                pullRequests, issueWorkflow);

        byte[] body = """
                {"action":"closed","repository":{"html_url":"https://github.com/acme/payments"},
                 "pull_request":{"number":42,"merged":true,"merge_commit_sha":"abc123",
                 "merged_at":"2026-10-30T12:00:00Z"}}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        service.accept("merge-42", "pull_request", body);

        assertEquals("MERGED", managed.getStatus());
        assertEquals("abc123", managed.getMergeCommitSha());
        verify(issueWorkflow).markPullRequestStatus(eq(managed), eq("MERGED"), eq("abc123"), any(Instant.class));
    }

    @Test void queuesRegisteredPushAndUsesDeliveryIdAsIdempotencyKey() {
        var repositories = mock(RepositoryRegistrationRepository.class);
        var deliveries = mock(WebhookDeliveryRepository.class);
        var jobs = mock(ScanJobService.class);
        RepositoryRegistration registration = new RepositoryRegistration("https://github.com/acme/payments", "acme", "payments", "main", true, null, Instant.now());
        registration.setId("repo-id");
        when(repositories.findByCanonicalUrl("https://github.com/acme/payments")).thenReturn(Optional.of(registration));
        when(deliveries.findByDeliveryId("delivery-123")).thenReturn(Optional.empty());
        when(deliveries.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var service = new GitHubWebhookService(tools.jackson.databind.json.JsonMapper.builder().build(), repositories, deliveries, jobs);
        byte[] payload = "{\"after\":\"abc123\",\"repository\":{\"html_url\":\"https://github.com/acme/payments\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var result = service.accept("delivery-123", "push", payload);
        assertEquals("scan_queued", result.outcome());
        verify(jobs).enqueue("repo-id", "webhook:delivery-123", "WEBHOOK:push", "abc123");
    }

    @Test void duplicateDeliveryDoesNotQueueAnotherJob() {
        var repositories = mock(RepositoryRegistrationRepository.class);
        var deliveries = mock(WebhookDeliveryRepository.class);
        var jobs = mock(ScanJobService.class);
        when(deliveries.findByDeliveryId("delivery-123")).thenReturn(Optional.of(new WebhookDelivery("delivery-123", "push", "repo", "scan_queued", Instant.now())));
        var service = new GitHubWebhookService(tools.jackson.databind.json.JsonMapper.builder().build(), repositories, deliveries, jobs);
        var result = service.accept("delivery-123", "push", "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertTrue(result.duplicate());
        verifyNoInteractions(jobs);
    }
}
