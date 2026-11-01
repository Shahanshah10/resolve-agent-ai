package com.shah.codeagent.webhook.service;

import java.time.Instant;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.shah.codeagent.patch.persistence.RepositoryPullRequestRepository;
import com.shah.codeagent.issue.service.IssueWorkflowService;
import com.shah.codeagent.repository.domain.GitHubRepositoryUrl;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
import com.shah.codeagent.scan.ScanJobService;
import com.shah.codeagent.webhook.domain.WebhookDelivery;
import com.shah.codeagent.webhook.persistence.WebhookDeliveryRepository;

@Service
public class GitHubWebhookService {
    private static final Set<String> SCAN_EVENTS = Set.of("push", "pull_request", "workflow_run", "code_scanning_alert", "dependabot_alert");
    private final ObjectMapper mapper;
    private final RepositoryRegistrationRepository repositories;
    private final WebhookDeliveryRepository deliveries;
    private final ScanJobService jobs;
    private final RepositoryPullRequestRepository pullRequests;
    private final IssueWorkflowService issueWorkflow;

    @Autowired
    public GitHubWebhookService(ObjectMapper mapper, RepositoryRegistrationRepository repositories,
                                WebhookDeliveryRepository deliveries, ScanJobService jobs,
                                RepositoryPullRequestRepository pullRequests, IssueWorkflowService issueWorkflow) {
        this.mapper = mapper;
        this.repositories = repositories;
        this.deliveries = deliveries;
        this.jobs = jobs;
        this.pullRequests = pullRequests;
        this.issueWorkflow = issueWorkflow;
    }

    public GitHubWebhookService(ObjectMapper mapper, RepositoryRegistrationRepository repositories,
                                WebhookDeliveryRepository deliveries, ScanJobService jobs) {
        this(mapper, repositories, deliveries, jobs, null, null);
    }

    public Result accept(String deliveryId, String eventType, byte[] body) {
        if (deliveryId == null || deliveryId.isBlank() || deliveryId.length() > 200)
            throw new IllegalArgumentException("X-GitHub-Delivery is required.");
        if (eventType == null || eventType.isBlank() || eventType.length() > 100)
            throw new IllegalArgumentException("X-GitHub-Event is required.");
        if (deliveries.findByDeliveryId(deliveryId).isPresent()) return new Result(true, "duplicate", null, null);
        JsonNode payload;
        try {
            payload = mapper.readTree(body);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Webhook JSON payload is invalid.");
        }
        JsonNode repoNode = payload.path("repository");
        String htmlUrl = repoNode.path("html_url").asString("");
        String revision = payload.path("after").asString("");
        if (revision.isBlank()) revision = payload.path("pull_request").path("head").path("sha").asString("");
        String repositoryId = null;
        String outcome = "ignored_event";
        String jobId = null;
        if ("pull_request".equals(eventType) && pullRequests != null && issueWorkflow != null) {
            outcome = processPullRequest(payload, repoNode);
        }
        if (SCAN_EVENTS.contains(eventType) && !htmlUrl.isBlank()) {
            GitHubRepositoryUrl url = GitHubRepositoryUrl.parse(htmlUrl);
            var registration = repositories.findByCanonicalUrl(url.canonicalUrl());
            if (registration.isPresent() && registration.get().isActive()) {
                repositoryId = registration.get().getId();
                var queued = jobs.enqueue(repositoryId, "webhook:" + deliveryId, "WEBHOOK:" + eventType, revision.isBlank() ? null : revision);
                if (!"pull_request_lifecycle_updated".equals(outcome))
                    outcome = "scan_queued";
                try {
                    jobId = queued == null ? null : queued.getId();
                } catch (Exception ignored) {
                    jobId = null;
                }
            } else outcome = "repository_not_registered_or_inactive";
        }
        try {
            deliveries.save(new WebhookDelivery(deliveryId, eventType, repositoryId, outcome, Instant.now()));
        } catch (DuplicateKeyException race) {
            return new Result(true, "duplicate", repositoryId, null);
        }
        return new Result(false, outcome, repositoryId, jobId);
    }

    private String processPullRequest(JsonNode payload, JsonNode repositoryNode) {
        String htmlUrl = repositoryNode.path("html_url").asString("");
        JsonNode pullRequestNode = payload.path("pull_request");
        int number = pullRequestNode.path("number").asInt(0);
        String action = payload.path("action").asString("");
        if (htmlUrl.isBlank() || number < 1 || action.isBlank()) return "ignored_pull_request_payload";
        GitHubRepositoryUrl url = GitHubRepositoryUrl.parse(htmlUrl);
        var registration = repositories.findByCanonicalUrl(url.canonicalUrl());
        if (registration.isEmpty()) return "repository_not_registered_or_inactive";
        var pullRequest = pullRequests.findByRepositoryIdAndNumber(registration.get().getId(), number);
        if (pullRequest.isEmpty()) return "pull_request_not_managed";
        var managed = pullRequest.get();
        Instant now = Instant.now();
        if ("closed".equals(action)) {
            if (pullRequestNode.path("merged").asBoolean(false)) {
                String sha = pullRequestNode.path("merge_commit_sha").asString("");
                String mergedAtText = pullRequestNode.path("merged_at").asString("");
                if (sha.isBlank() || mergedAtText.isBlank())
                    throw new IllegalArgumentException("Merged pull request webhook lacks merge metadata.");
                Instant mergedAt = Instant.parse(mergedAtText);
                managed.merged(sha, mergedAt, now);
                pullRequests.save(managed);
                issueWorkflow.markPullRequestStatus(managed, "MERGED", sha, mergedAt);
            } else {
                managed.closed(now);
                pullRequests.save(managed);
                issueWorkflow.markPullRequestStatus(managed, "CLOSED", null, null);
            }
        } else if ("reopened".equals(action)) {
            managed.opened(number, managed.getUrl(), now);
            pullRequests.save(managed);
            issueWorkflow.markPullRequestStatus(managed, "OPEN", null, null);
        } else {
            return "ignored_pull_request_action";
        }
        return "pull_request_lifecycle_updated";
    }

    public record Result(boolean duplicate, String outcome, String repositoryId, String jobId) {
    }
}
