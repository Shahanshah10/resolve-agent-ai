package com.shah.codeagent.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class OllamaConfig {

    @Bean
    public RestClient ollamaRestClient(RestClient.Builder builder, @Value("${codeagent.ai.base-url}") String baseUrl) {
        return builder
                .baseUrl(baseUrl)
                .build();
    }
}