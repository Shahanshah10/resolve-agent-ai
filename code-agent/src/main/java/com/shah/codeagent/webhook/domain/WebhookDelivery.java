package com.shah.codeagent.webhook.domain;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("webhook_deliveries")
public class WebhookDelivery {
    @Id
    private String id;
    @Indexed(unique = true, name = "delivery_id_unique")
    private String deliveryId;
    private String eventType;
    private String repositoryId;
    private String outcome;
    private Instant receivedAt;

    public WebhookDelivery() {
    }

    public WebhookDelivery(String deliveryId, String eventType, String repositoryId, String outcome, Instant receivedAt) {
        this.deliveryId = deliveryId;
        this.eventType = eventType;
        this.repositoryId = repositoryId;
        this.outcome = outcome;
        this.receivedAt = receivedAt;
    }

    public String getId() {
        return id;
    }

    public String getDeliveryId() {
        return deliveryId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getRepositoryId() {
        return repositoryId;
    }

    public String getOutcome() {
        return outcome;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }
}
