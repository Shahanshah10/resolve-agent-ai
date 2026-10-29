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

class GitHubWebhookServiceTests {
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
