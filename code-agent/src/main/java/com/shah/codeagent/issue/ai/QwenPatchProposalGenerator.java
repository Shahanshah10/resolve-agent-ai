package com.shah.codeagent.ai.service;

import java.util.List;
import java.util.Map;

import com.shah.codeagent.issue.PatchProposalGenerator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class QwenPatchProposalGenerator implements PatchProposalGenerator  {

    private static final int MAX_SOURCE_LENGTH = 200_000;

    private final RestClient restClient;
    private final JsonMapper jsonMapper;
    private final String model;
    private final double temperature;

    public QwenPatchProposalGenerator(RestClient.Builder restClientBuilder, JsonMapper jsonMapper,
            @Value("${code-agent.patch-ai.base-url:http://localhost:11434/v1}") String baseUrl,
            @Value("${code-agent.patch-ai.model:qwen2.5-coder:3b}") String model,
            @Value("${code-agent.patch-ai.api-key:}") String apiKey,
            @Value("${code-agent.patch-ai.temperature:0.0}") double temperature) {

        this.restClient = restClientBuilder
                .baseUrl(baseUrl)
                .defaultHeaders(headers -> {
                    headers.setContentType(MediaType.APPLICATION_JSON);

                    if (apiKey != null && !apiKey.isBlank()) {
                        headers.setBearerAuth(apiKey);
                    }
                })
                .build();

        this.jsonMapper = jsonMapper;
        this.model = model;
        this.temperature = temperature;
    }

    @Override
    public String generatePatch(String filePath, String sourceCode, String issueDescription) {

        validateInput(filePath, sourceCode, issueDescription);

        Map<String, Object> requestBody = Map.of(
                "model", model,
                "temperature", temperature,
                "stream", false,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of(
                                "role", "system",
                                "content", """
                                        You are an expert Java software engineer.
                                        Generate a minimal, safe unified diff patch.

                                        Rules:
                                        1. Fix only the described issue.
                                        2. Preserve existing architecture and coding style.
                                        3. Do not invent classes, methods, or dependencies.
                                        4. Do not modify unrelated functionality.
                                        5. Return a valid unified diff.
                                        6. Do not include markdown code fences.
                                        7. Return JSON with a single property named "patch".
                                        8. If a safe fix cannot be determined, return an empty patch.
                                        """
                        ),
                        Map.of(
                                "role", "user",
                                "content", """
                                        File path:
                                        %s

                                        Issue:
                                        %s

                                        Source code:
                                        %s

                                        Generate the minimal unified diff patch.
                                        """.formatted(filePath, issueDescription, sourceCode)
                        )
                )
        );

        String response = restClient.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(String.class);

        if (response == null || response.isBlank()) {
            throw new IllegalStateException("Ollama returned an empty response.");
        }

        try {
            JsonNode root = jsonMapper.readTree(response);

            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                throw new IllegalStateException(
                        "Ollama response does not contain any choices.");
            }

            String content = choices.get(0)
                    .path("message")
                    .path("content")
                    .asString("");

            if (content.isBlank()) {
                throw new IllegalStateException(
                        "Ollama returned empty patch content.");
            }

            JsonNode patchResponse = jsonMapper.readTree(content);
            String patch = patchResponse.path("patch").asString("");

            if (patch.isBlank()) {
                throw new IllegalStateException(
                        "Qwen could not generate a safe patch.");
            }

            return validatePatch(patch);

        } catch (IllegalStateException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Failed to parse Qwen patch response.", exception);
        }
    }

    private void validateInput(
            String filePath,
            String sourceCode,
            String issueDescription) {

        if (filePath == null || filePath.isBlank()) {
            throw new IllegalArgumentException("File path is required.");
        }

        if (sourceCode == null || sourceCode.isBlank()) {
            throw new IllegalArgumentException("Source code is required.");
        }

        if (sourceCode.length() > MAX_SOURCE_LENGTH) {
            throw new IllegalArgumentException(
                    "Source code exceeds the maximum allowed length.");
        }

        if (issueDescription == null || issueDescription.isBlank()) {
            throw new IllegalArgumentException("Issue description is required.");
        }
    }

    private String validatePatch(String patch) {

        String normalizedPatch = patch.strip();

        if (normalizedPatch.contains("```")) {
            throw new IllegalStateException(
                    "Generated patch contains unexpected markdown fences.");
        }

        if (!normalizedPatch.contains("--- ")
                || !normalizedPatch.contains("\n+++ ")) {
            throw new IllegalStateException(
                    "Generated response is not a valid unified diff.");
        }

        return normalizedPatch;
    }
}