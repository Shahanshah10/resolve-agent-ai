package com.shah.codeagent.patch.git;

import com.shah.codeagent.patch.config.PatchPipelineProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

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
        JsonNode response = client.post().uri("/repos/{owner}/{repo}/pulls", owner, repo)
                .body(Map.of("title", title, "head", head, "base", base, "body", body))
                .retrieve().body(JsonNode.class);
        JsonNode urlNode = response == null ? null : response.path("html_url");
        String pullRequestUrl = urlNode == null ? null : urlNode.asString();
        if (pullRequestUrl == null || pullRequestUrl.isBlank())
            throw new IllegalStateException("GitHub did not return a pull request URL.");
        return pullRequestUrl;
    }
}
