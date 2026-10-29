package com.shah.codeagent.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "code-agent")
public record CodeAgentProperties(
        @NotBlank String expectedMongoDatabase
) {
}
