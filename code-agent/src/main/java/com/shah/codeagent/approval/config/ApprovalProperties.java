package com.shah.codeagent.approval.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@ConfigurationProperties(prefix = "code-agent.approval")
public record ApprovalProperties(String reviewers, Duration tokenTtl, String publicBaseUrl) {
    public ApprovalProperties {
        reviewers = reviewers == null ? "" : reviewers;
        tokenTtl = tokenTtl == null ? Duration.ofHours(24) : tokenTtl;
        publicBaseUrl = publicBaseUrl == null || publicBaseUrl.isBlank()
                ? "http://localhost:8080" : publicBaseUrl.replaceAll("/+$", "");
        if (tokenTtl.isNegative() || tokenTtl.isZero() || tokenTtl.compareTo(Duration.ofDays(7)) > 0) {
            throw new IllegalArgumentException("Approval token TTL must be between 1 second and 7 days.");
        }
    }

    /**
     * Format: username=email,username2=email2. This is an authorization allowlist, not an identity provider.
     */
    public Map<String, String> reviewerDirectory() {
        Map<String, String> result = new LinkedHashMap<>();
        for (String item : reviewers.split(",")) {
            if (item.isBlank()) continue;
            int split = item.indexOf('=');
            if (split < 1 || split == item.length() - 1) {
                throw new IllegalStateException("CODE_AGENT_APPROVAL_REVIEWERS must use username=email entries separated by commas.");
            }
            String username = item.substring(0, split).trim();
            String email = item.substring(split + 1).trim();
            if (username.isBlank() || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
                throw new IllegalStateException("Configured approval reviewer identity is invalid.");
            }
            result.put(username, email);
        }
        return Map.copyOf(result);
    }
}
