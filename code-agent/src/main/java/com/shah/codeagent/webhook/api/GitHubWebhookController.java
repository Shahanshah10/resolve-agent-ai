package com.shah.codeagent.webhook.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import com.shah.codeagent.webhook.service.GitHubWebhookService;
import com.shah.codeagent.webhook.service.GitHubWebhookSignatureVerifier;

@RestController
@RequestMapping("/api/v1/webhooks/github")
public class GitHubWebhookController {
    private final GitHubWebhookSignatureVerifier signatures;
    private final GitHubWebhookService webhooks;

    public GitHubWebhookController(GitHubWebhookSignatureVerifier signatures, GitHubWebhookService webhooks) {
        this.signatures = signatures;
        this.webhooks = webhooks;
    }

    @PostMapping
    public ResponseEntity<?> receive(@RequestBody byte[] body,
                                     @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
                                     @RequestHeader(value = "X-GitHub-Delivery", required = false) String delivery,
                                     @RequestHeader(value = "X-GitHub-Event", required = false) String event) {
        if (body == null || body.length > 1_000_000)
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(new WebhookError("Webhook payload is too large."));
        if (!signatures.isValid(body, signature))
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new WebhookError("Invalid webhook signature."));
        var result = webhooks.accept(delivery, event, body);
        return ResponseEntity.accepted().body(result);
    }

    public record WebhookError(String error) {
    }
}
