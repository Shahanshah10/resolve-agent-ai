package com.shah.codeagent.issue;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import com.shah.codeagent.issue.domain.CodeIssue;

import java.util.List;
import java.util.Map;

@Component
public class LocalOpenAiPatchProposalGenerator implements PatchProposalGenerator {
    private final RestClient client;
    private final String model;

    public LocalOpenAiPatchProposalGenerator(RestClient.Builder builder,
                                             @Value("${code-agent.ai.base-url:http://localhost:11434/v1}") String baseUrl,
                                             @Value("${code-agent.ai.model:qwen2.5-coder:7b}") String model,
                                             @Value("${code-agent.ai.api-key:}") String apiKey) {
        if (baseUrl == null || baseUrl.isBlank()) throw new IllegalArgumentException("Local AI base URL is required.");
        var configured = builder.baseUrl(baseUrl.trim()).defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE);
        if (apiKey != null && !apiKey.isBlank()) configured.defaultHeader("Authorization", "Bearer " + apiKey.trim());
        this.client = configured.build();
        this.model = model == null || model.isBlank() ? "qwen2.5-coder:7b" : model.trim();
    }

    @Override
    public String generate(CodeIssue issue, String sourceText) {
        if (issue == null || sourceText == null) throw new IllegalArgumentException("Issue and source text are required.");
        if (sourceText.length() > 200_000) throw new IllegalArgumentException("Source file exceeds AI patch generation limit.");
        String userPrompt = "Create the smallest safe unified diff that fixes this finding. "
                + "Return JSON with only a string field named patch. Do not use markdown or explain.\n"
                + "Rule: " + issue.getRuleId() + "\nTitle: " + issue.getTitle() + "\n"
                + "Description: " + issue.getDescription() + "\nFile: " + issue.getFilePath() + "\n"
                + "Evidence: " + issue.getEvidence() + "\n\nSOURCE\n" + sourceText;
        Map<String, Object> body = Map.of(
                "model", model,
                "temperature", 0,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", "You are a repository patch generator. Produce an exact text-only unified diff. Never alter protected files or issue unrelated code."),
                        Map.of("role", "user", "content", userPrompt)));
        JsonNode response = client.post().uri("/chat/completions").contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().body(JsonNode.class);
        if (response == null) throw new IllegalStateException("Local AI returned no response.");
        JsonNode content = response.path("choices").path(0).path("message").path("content");
        if (!content.isTextual() || content.asText().isBlank()) {
            throw new IllegalStateException("Local AI returned no patch content.");
        }
        try {
            JsonNode parsed = tools.jackson.databind.json.JsonMapper.builder().build()
                    .readTree(content.asText());
            JsonNode patch = parsed.path("patch");
            if (!patch.isTextual() || patch.asText().isBlank()) {
                throw new IllegalStateException("Local AI response did not contain a patch string.");
            }
            return patch.asText();
        } catch (tools.jackson.core.JacksonException exception) {
            throw new IllegalStateException("Local AI response was not valid JSON.", exception);
        }
    }
}
