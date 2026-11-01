package com.shah.codeagent.patch.git;

import com.shah.codeagent.patch.config.PatchPipelineProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Map;

@Component
public class GitHubPullRequestClient {
    private final RestClient client;

    public GitHubPullRequestClient(RestClient.Builder builder, PatchPipelineProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getGitTimeout());
        requestFactory.setReadTimeout(properties.getGitTimeout());
        RestClient.Builder configured = builder.requestFactory(requestFactory).baseUrl(properties.getBaseUrl())
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28");
        if (properties.getGithubToken() != null && !properties.getGithubToken().isBlank())
            configured.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getGithubToken().trim());
        this.client = configured.build();
    }

    public String createPullRequest(String owner, String repo, String head, String base, String title, String body) {
        return createPullRequestDetails(owner, repo, head, base, title, body).url();
    }

    public PullRequestDetails createPullRequestDetails(
            String owner, String repo, String head, String base, String title, String body) {
        JsonNode response = client.post().uri("/repos/{owner}/{repo}/pulls", owner, repo)
                .body(Map.of("title", title, "head", head, "base", base, "body", body))
                .retrieve().body(JsonNode.class);
        JsonNode urlNode = response == null ? null : response.path("html_url");
        String pullRequestUrl = urlNode == null ? null : urlNode.asString();
        JsonNode numberNode = response == null ? null : response.path("number");
        if (pullRequestUrl == null || pullRequestUrl.isBlank() || numberNode == null || !numberNode.isNumber())
            throw new IllegalStateException("GitHub did not return a pull request URL and number.");
        return new PullRequestDetails(numberNode.asInt(), pullRequestUrl);
    }

    public PullRequestStatus getPullRequestStatus(String owner, String repo, int number) {
        JsonNode response = client.get()
                .uri("/repos/{owner}/{repo}/pulls/{number}", owner, repo, number)
                .retrieve().body(JsonNode.class);
        if (response == null) {
            throw new IllegalStateException("GitHub returned an empty pull request response.");
        }

        String state = response.path("state").asString("");
        if (!"open".equals(state) && !"closed".equals(state)) {
            throw new IllegalStateException("GitHub returned an invalid pull request state.");
        }

        boolean merged = response.path("merged").asBoolean(false);
        String mergeCommitSha = response.path("merge_commit_sha").asString("");
        String mergedAtText = response.path("merged_at").asString("");
        Instant mergedAt = null;
        if (merged) {
            if (mergeCommitSha.isBlank() || mergedAtText.isBlank()) {
                throw new IllegalStateException("GitHub returned a merged pull request without merge metadata.");
            }
            mergedAt = Instant.parse(mergedAtText);
        }
        return new PullRequestStatus(state.toUpperCase(java.util.Locale.ROOT), merged, mergeCommitSha, mergedAt);
    }

    public record PullRequestDetails(int number, String url) {
    }

    public record PullRequestStatus(String state, boolean merged, String mergeCommitSha, Instant mergedAt) {
    }
}
