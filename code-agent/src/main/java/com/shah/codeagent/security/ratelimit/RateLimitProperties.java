package com.shah.codeagent.security.ratelimit;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "code-agent.rate-limit")
public class RateLimitProperties {
    @Min(1)
    @Max(10000)
    private int requestsPerMinute = 60;
    @Min(1)
    @Max(20000)
    private int webhookRequestsPerMinute = 120;
    @Min(100)
    @Max(100000)
    private int maxTrackedClients = 10000;

    public int getRequestsPerMinute() {
        return requestsPerMinute;
    }

    public void setRequestsPerMinute(int value) {
        this.requestsPerMinute = value;
    }

    public int getWebhookRequestsPerMinute() {
        return webhookRequestsPerMinute;
    }

    public void setWebhookRequestsPerMinute(int value) {
        this.webhookRequestsPerMinute = value;
    }

    public int getMaxTrackedClients() {
        return maxTrackedClients;
    }

    public void setMaxTrackedClients(int value) {
        this.maxTrackedClients = value;
    }
}
