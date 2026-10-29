package com.shah.codeagent.webhook.persistence;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;
import com.shah.codeagent.webhook.domain.WebhookDelivery;

public interface WebhookDeliveryRepository extends MongoRepository<WebhookDelivery, String> {
    Optional<WebhookDelivery> findByDeliveryId(String deliveryId);
}
