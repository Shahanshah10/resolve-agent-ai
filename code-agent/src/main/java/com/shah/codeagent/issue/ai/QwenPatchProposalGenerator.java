
package com.shah.codeagent.issue.ai;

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
public class QwenPatchProposalGenerator implements PatchProposalGenerator {

    private static final int MAX_SOURCE_LENGTH = 200_000;

    private final RestClient restClient;
    private final JsonMapper jsonMapper;
    private final String model;
    private final double temperature;

    public QwenPatchProposalGenerator(
            RestClient.Builder restClientBuilder,
            JsonMapper jsonMapper,
            @Value("${code-agent.patch-ai.base-url:http://localhost:11434/v1}")
            String baseUrl,
            @Value("${code-agent.patch-ai.model:qwen2.5-coder:3b}")
            String model,
            @Value("${code-agent.patch-ai.api-key:}")
            String apiKey,
            @Value("${code-agent.patch-ai.temperature:0.0}")
            double temperature) {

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
    public String generateUpdatedSource(
            String filePath,
            String sourceCode,
            String issueDescription) {
        return generate(filePath, sourceCode, issueDescription).updatedSource();
    }

    @Override
    public GeneratedSource generate(
            String filePath,
            String sourceCode,
            String issueDescription) {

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
                                        
                                        Your task is to fix the given Java source file.
                                        
                                        IMPORTANT:
                                        Return the COMPLETE updated source file.
                                        Do not return a unified diff.
                                        
                                        Rules:
                                        1. Fix only the described issue.
                                        2. Preserve existing architecture.
                                        3. Preserve package and class names.
                                        4. Do not invent dependencies.
                                        5. Do not modify unrelated functionality.
                                        6. Preserve existing formatting.
                                        7. Do not omit unchanged methods or fields.
                                        8. Do not use placeholders.
                                        9. Do not include markdown fences.
                                        10. Return valid JSON with "updatedSource" and a concise
                                            "explanation" of the fix and its expected effect.
                                        11. If a safe fix cannot be determined,
                                            return an empty updatedSource.
                                        """
                        ),
                        Map.of(
                                "role", "user",
                                "content", """
                                        File path:
                                        %s
                                        
                                        Issue:
                                        %s
                                        
                                        Original source:
                                        %s
                                        
                                        Return the complete corrected Java source.
                                        """.formatted(
                                        filePath,
                                        issueDescription,
                                        sourceCode)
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
            throw new IllegalStateException(
                    "Ollama returned an empty response.");
        }

        try {
            JsonNode root = jsonMapper.readTree(response);
            JsonNode choices = root.path("choices");

            if (!choices.isArray() || choices.isEmpty()) {
                throw new IllegalStateException(
                        "Ollama response does not contain choices.");
            }

            String content = choices.get(0)
                    .path("message")
                    .path("content")
                    .asString("");

            if (content.isBlank()) {
                throw new IllegalStateException(
                        "Ollama returned empty content.");
            }

            JsonNode result = jsonMapper.readTree(content);

            String updatedSource = result
                    .path("updatedSource")
                    .asString("");

            if (updatedSource.isBlank()) {
                throw new IllegalStateException(
                        "Qwen could not generate a safe source update.");
            }

            if (updatedSource.contains("```")) {
                throw new IllegalStateException(
                        "Qwen returned Markdown instead of Java source.");
            }

            String explanation = result.path("explanation").asString("").trim();
            if (explanation.isBlank() || explanation.length() > 2000) {
                throw new IllegalStateException("Qwen did not return a bounded fix explanation.");
            }
            return new GeneratedSource(updatedSource, explanation);

        } catch (IllegalStateException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Failed to parse Qwen response.",
                    exception);
        }
    }

    private void validateInput(
            String filePath,
            String sourceCode,
            String issueDescription) {

        if (filePath == null || filePath.isBlank()) {
            throw new IllegalArgumentException(
                    "File path is required.");
        }

        if (sourceCode == null || sourceCode.isBlank()) {
            throw new IllegalArgumentException(
                    "Source code is required.");
        }

        if (sourceCode.length() > MAX_SOURCE_LENGTH) {
            throw new IllegalArgumentException(
                    "Source code exceeds maximum allowed length.");
        }

        if (issueDescription == null || issueDescription.isBlank()) {
            throw new IllegalArgumentException(
                    "Issue description is required.");
        }
    }
}
