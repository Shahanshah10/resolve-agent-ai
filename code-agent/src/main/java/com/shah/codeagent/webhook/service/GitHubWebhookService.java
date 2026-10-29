package com.shah.codeagent.webhook.service;

import java.time.Instant;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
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

    public GitHubWebhookService(ObjectMapper mapper, RepositoryRegistrationRepository repositories, WebhookDeliveryRepository deliveries, ScanJobService jobs) {
        this.mapper = mapper;
        this.repositories = repositories;
        this.deliveries = deliveries;
        this.jobs = jobs;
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
        if (SCAN_EVENTS.contains(eventType) && !htmlUrl.isBlank()) {
            GitHubRepositoryUrl url = GitHubRepositoryUrl.parse(htmlUrl);
            var registration = repositories.findByCanonicalUrl(url.canonicalUrl());
            if (registration.isPresent() && registration.get().isActive()) {
                repositoryId = registration.get().getId();
                var queued = jobs.enqueue(repositoryId, "webhook:" + deliveryId, "WEBHOOK:" + eventType, revision.isBlank() ? null : revision);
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

    public record Result(boolean duplicate, String outcome, String repositoryId, String jobId) {
    }
}
