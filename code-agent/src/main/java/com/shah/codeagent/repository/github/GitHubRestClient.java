package com.shah.codeagent.repository.github;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

/**
 * GitHub REST adapter. It only reads repository metadata and security alerts; it never clones or executes code.
 */
@Component
public class GitHubRestClient implements GitHubClient {
    private final RestClient client;
    private final boolean tokenConfigured;

    public GitHubRestClient(RestClient.Builder builder, @Value("${code-agent.github.api-token:}") String token) {
        RestClient.Builder configured = builder.baseUrl("https://api.github.com")
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28");
        this.tokenConfigured = token != null && !token.isBlank();
        if (tokenConfigured) configured.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token.trim());
        this.client = configured.build();
    }

    @Override
    public RepositoryMetadata getRepository(String owner, String repository) {
        requireToken();
        JsonNode json = client.get().uri("/repos/{owner}/{repo}", owner, repository).retrieve().body(JsonNode.class);
        if (json == null) throw new IllegalStateException("GitHub returned an empty repository response.");
        JsonNode permissions = json.path("permissions");
        return new RepositoryMetadata(json.path("owner").path("login").asString(owner),
                json.path("name").asString(repository), json.path("default_branch").asString("main"),
                permissions.path("pull").asBoolean(false) || permissions.path("push").asBoolean(false)
                        || permissions.path("admin").asBoolean(false),
                permissions.path("push").asBoolean(false) || permissions.path("admin").asBoolean(false));
    }

    @Override
    public ScanSnapshot discoverFindings(String owner, String repository, String revisionHint) {
        requireToken();
        JsonNode repo = client.get().uri("/repos/{owner}/{repo}", owner, repository).retrieve().body(JsonNode.class);
        if (repo == null) throw new IllegalStateException("GitHub returned an empty repository response.");
        String branch = repo.path("default_branch").asString("main");
        String revision = revisionHint;
        if (revision == null || revision.isBlank()) {
            JsonNode commit = client.get().uri("/repos/{owner}/{repo}/commits/{branch}", owner, repository, branch)
                    .retrieve().body(JsonNode.class);
            revision = commit == null ? "unknown" : commit.path("sha").asString("unknown");
        }
        List<RawFinding> findings = new ArrayList<>();
        readAlerts(owner, repository, "code-scanning/alerts", "code-scanning", findings);
        readAlerts(owner, repository, "dependabot/alerts", "dependabot", findings);
        return new ScanSnapshot(revision, branch, List.copyOf(findings));
    }

    private void readAlerts(String owner, String repository, String endpoint, String source, List<RawFinding> output) {
        try {
            JsonNode alerts = client.get().uri("/repos/" + owner + "/" + repository + "/" + endpoint + "?state=open&per_page=100")
                    .retrieve().body(JsonNode.class);
            if (alerts == null || !alerts.isArray()) return;
            for (JsonNode alert : alerts) {
                JsonNode rule = alert.path("rule");
                JsonNode location = alert.path("most_recent_instance").path("location");
                String severity = source.equals("dependabot")
                        ? alert.path("security_vulnerability").path("severity").asString("unknown")
                        : rule.path("security_severity_level").asString(rule.path("severity").asString("unknown"));
                String title = rule.path("description").asString(source + " alert #" + alert.path("number").asString());
                String path = location.path("path").asString("unknown");
                String fingerprint = alert.path("most_recent_instance").path("fingerprint").asString("");
                output.add(new RawFinding(rule.path("id").asString(source + "-" + alert.path("number").asString()), title,
                        alert.path("most_recent_instance").path("message").asString(""), path, severity, "medium",
                        "GitHub " + source + " alert #" + alert.path("number").asString(), source, fingerprint,
                        location.path("start_line").isNumber() ? location.path("start_line").asInt() : null));
            }
        } catch (RestClientResponseException ex) {
            // 404/403 commonly mean the repository has not enabled this feature or the token lacks that permission.
            if (ex.getStatusCode().value() != 403 && ex.getStatusCode().value() != 404) throw ex;
        }
    }

    private void requireToken() {
        // Do not allow unauthenticated repository registration or discovery.
        // GitHub may permit public reads, but CodeAgent onboarding requires authenticated permission validation.
        // Token value itself is never logged.
        if (!tokenConfigured)
            throw new IllegalStateException("GITHUB_TOKEN must be configured for repository verification and scans.");
    }
}
