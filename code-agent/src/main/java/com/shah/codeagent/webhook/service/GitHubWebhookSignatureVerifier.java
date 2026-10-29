package com.shah.codeagent.webhook.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GitHubWebhookSignatureVerifier {
    private final String secret;
    public GitHubWebhookSignatureVerifier(@Value("${code-agent.github.webhook-secret:}") String secret) { this.secret = secret == null ? "" : secret; }

    public boolean isValid(byte[] body, String signatureHeader) {
        if (secret.isBlank() || body == null || signatureHeader == null || !signatureHeader.startsWith("sha256=")) return false;
        final byte[] provided;
        try { provided = HexFormat.of().parseHex(signatureHeader.substring("sha256=".length())); }
        catch (IllegalArgumentException ex) { return false; }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(body);
            return MessageDigest.isEqual(expected, provided);
        } catch (Exception ex) { throw new IllegalStateException("Unable to verify webhook signature.", ex); }
    }
}
