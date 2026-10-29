package com.shah.codeagent.repository.github;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GitHubRestClientTest {
    private static final String API = "https://api.github.com";

    @Test
    void requiresTokenBeforeRepositoryRead() {
        GitHubRestClient client = new GitHubRestClient(RestClient.builder(), "  ");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> client.getRepository("owner", "repo"));
        assertTrue(error.getMessage().contains("GITHUB_TOKEN"));
    }

    @Test
    void mapsRepositoryPermissionsAndUsesFallbackValues() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GitHubRestClient client = new GitHubRestClient(builder, " token ");
        server.expect(requestTo(API + "/repos/acme/app"))
                .andRespond(withSuccess("{\"owner\":{\"login\":\"ACME\"},\"name\":\"app\","
                        + "\"permissions\":{\"pull\":true,\"push\":false,\"admin\":false}}",
                        MediaType.APPLICATION_JSON));
        GitHubClient.RepositoryMetadata metadata = client.getRepository("acme", "app");
        assertEquals("ACME", metadata.owner());
        assertEquals("app", metadata.name());
        assertEquals("main", metadata.defaultBranch());
        assertTrue(metadata.canRead());
        assertFalse(metadata.canPush());
        server.verify();
    }

    @Test
    void repositoryWithPushPermissionCanReadAndPush() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GitHubRestClient client = new GitHubRestClient(builder, "token");
        server.expect(requestTo(API + "/repos/acme/app"))
                .andRespond(withSuccess("{\"permissions\":{\"push\":true}}", MediaType.APPLICATION_JSON));
        GitHubClient.RepositoryMetadata metadata = client.getRepository("acme", "app");
        assertEquals("acme", metadata.owner());
        assertEquals("app", metadata.name());
        assertEquals("main", metadata.defaultBranch());
        assertTrue(metadata.canRead());
        assertTrue(metadata.canPush());
        server.verify();
    }

    @Test
    void rejectsEmptyRepositoryResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GitHubRestClient client = new GitHubRestClient(builder, "token");
        server.expect(requestTo(API + "/repos/acme/app"))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
        assertThrows(IllegalStateException.class, () -> client.getRepository("acme", "app"));
        server.verify();
    }

    @Test
    void discoveryUsesProvidedRevisionAndReadsBothAlertSources() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GitHubRestClient client = new GitHubRestClient(builder, "token");
        server.expect(requestTo(API + "/repos/acme/app"))
                .andRespond(withSuccess("{\"default_branch\":\"trunk\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(API + "/repos/acme/app/code-scanning/alerts?state=open&per_page=100"))
                .andRespond(withSuccess("[{\"number\":1,\"rule\":{\"id\":\"rule-1\",\"description\":\"SQL issue\","
                        + "\"security_severity_level\":\"high\"},\"most_recent_instance\":{\"location\":{\"path\":\"src/A.java\"},"
                        + "\"fingerprint\":\"fingerprint\",\"message\":\"unsafe input\"}}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo(API + "/repos/acme/app/dependabot/alerts?state=open&per_page=100"))
                .andRespond(withSuccess("[{\"number\":2,\"security_vulnerability\":{\"severity\":\"critical\"},"
                        + "\"most_recent_instance\":{\"location\":{\"path\":\"pom.xml\"},\"message\":\"upgrade\"}}]",
                        MediaType.APPLICATION_JSON));

        GitHubClient.ScanSnapshot result = client.discoverFindings("acme", "app", "pinned-revision");

        assertEquals("pinned-revision", result.revision());
        assertEquals("trunk", result.branch());
        assertEquals(2, result.findings().size());
        GitHubClient.RawFinding code = result.findings().get(0);
        assertEquals("rule-1", code.ruleId());
        assertEquals("SQL issue", code.title());
        assertEquals("unsafe input", code.description());
        assertEquals("src/A.java", code.filePath());
        assertEquals("high", code.severity());
        assertEquals("medium", code.confidence());
        assertEquals("code-scanning", code.source());
        assertEquals("fingerprint", code.externalFingerprint());
        GitHubClient.RawFinding dependency = result.findings().get(1);
        assertEquals("dependabot-2", dependency.ruleId());
        assertEquals("dependabot alert #2", dependency.title());
        assertEquals("pom.xml", dependency.filePath());
        assertEquals("critical", dependency.severity());
        assertEquals("dependabot", dependency.source());
        assertEquals("", dependency.externalFingerprint());
        server.verify();
    }

    @Test
    void discoveryLooksUpDefaultBranchHeadWhenRevisionHintMissing() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GitHubRestClient client = new GitHubRestClient(builder, "token");
        server.expect(requestTo(API + "/repos/acme/app"))
                .andRespond(withSuccess("{\"default_branch\":\"main\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(API + "/repos/acme/app/commits/main"))
                .andRespond(withSuccess("{\"sha\":\"head-sha\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(API + "/repos/acme/app/code-scanning/alerts?state=open&per_page=100"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(API + "/repos/acme/app/dependabot/alerts?state=open&per_page=100"))
                .andRespond(withSuccess("null", MediaType.APPLICATION_JSON));

        GitHubClient.ScanSnapshot result = client.discoverFindings("acme", "app", " ");

        assertEquals("head-sha", result.revision());
        assertEquals("main", result.branch());
        assertTrue(result.findings().isEmpty());
        server.verify();
    }

    @Test
    void toleratesDisabledAlertEndpointsButPropagatesOtherHttpErrors() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GitHubRestClient client = new GitHubRestClient(builder, "token");
        server.expect(requestTo(API + "/repos/acme/app"))
                .andRespond(withSuccess("{\"default_branch\":\"main\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(API + "/repos/acme/app/code-scanning/alerts?state=open&per_page=100"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));
        server.expect(requestTo(API + "/repos/acme/app/dependabot/alerts?state=open&per_page=100"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        GitHubClient.ScanSnapshot noAlerts = client.discoverFindings("acme", "app", "revision");
        assertTrue(noAlerts.findings().isEmpty());
        server.verify();

        RestClient.Builder errorBuilder = RestClient.builder();
        MockRestServiceServer errorServer = MockRestServiceServer.bindTo(errorBuilder).build();
        GitHubRestClient errorClient = new GitHubRestClient(errorBuilder, "token");
        errorServer.expect(requestTo(API + "/repos/acme/app"))
                .andRespond(withSuccess("{\"default_branch\":\"main\"}", MediaType.APPLICATION_JSON));
        errorServer.expect(requestTo(API + "/repos/acme/app/code-scanning/alerts?state=open&per_page=100"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertThrows(org.springframework.web.client.RestClientResponseException.class,
                () -> errorClient.discoverFindings("acme", "app", "revision"));
        errorServer.verify();
    }
}
