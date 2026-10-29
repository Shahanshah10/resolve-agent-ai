package com.shah.codeagent.webhook;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import com.shah.codeagent.webhook.service.GitHubWebhookSignatureVerifier;

class GitHubWebhookSignatureVerifierTests {
    @Test void acceptsValidSignatureAndRejectsTampering() throws Exception {
        String secret = "test-secret";
        byte[] body = "{\"action\":\"opened\"}".getBytes(StandardCharsets.UTF_8);
        Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = "sha256=" + HexFormat.of().formatHex(mac.doFinal(body));
        var verifier = new GitHubWebhookSignatureVerifier(secret);
        assertTrue(verifier.isValid(body, signature));
        assertFalse(verifier.isValid("tampered".getBytes(StandardCharsets.UTF_8), signature));
        assertFalse(verifier.isValid(body, "sha1=deadbeef"));
    }
    @Test void failsClosedWhenSecretMissing() {
        assertFalse(new GitHubWebhookSignatureVerifier("").isValid(new byte[]{1}, "sha256=00"));
    }
}
