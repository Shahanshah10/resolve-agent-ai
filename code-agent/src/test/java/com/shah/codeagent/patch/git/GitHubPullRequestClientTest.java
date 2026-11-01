package com.shah.codeagent.patch.git;

import com.shah.codeagent.patch.config.PatchPipelineProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GitHubPullRequestClientTest {
    @Test
    void createsPullRequestUsingRepositoryAndBranchMetadata() throws ReflectiveOperationException {
        PatchPipelineProperties properties = new PatchPipelineProperties();
        properties.setBaseUrl("https://api.example.test");
        properties.setGitTimeout(Duration.ofSeconds(12));
        properties.setGithubToken(" token ");
        Fixture fixture = new Fixture(properties, "https://github.com/acme/app/pull/42");

        assertEquals("https://github.com/acme/app/pull/42",
                fixture.facade.createPullRequest("acme", "app", "feature", "main", "patch title", "approved"));

        verify(fixture.builder).baseUrl("https://api.example.test");
        verify(fixture.builder).defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json");
        verify(fixture.builder).defaultHeader("X-GitHub-Api-Version", "2022-11-28");
        ArgumentCaptor<SimpleClientHttpRequestFactory> factoryCaptor =
                ArgumentCaptor.forClass(SimpleClientHttpRequestFactory.class);
        verify(fixture.builder).requestFactory(factoryCaptor.capture());
        assertEquals(12_000, timeoutMillis(factoryCaptor.getValue(), "connectTimeout"));
        assertEquals(12_000, timeoutMillis(factoryCaptor.getValue(), "readTimeout"));
        verify(fixture.request).retrieve();
        verify(fixture.response).body(JsonNode.class);

        verify(fixture.builder).defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer token");
        verify(fixture.post).uri("/repos/{owner}/{repo}/pulls", "acme", "app");
        ArgumentCaptor<Object> bodyCaptor = ArgumentCaptor.forClass(Object.class);
        verify(fixture.request).body(bodyCaptor.capture());
        Map<?, ?> body = (Map<?, ?>) bodyCaptor.getValue();
        assertEquals("patch title", body.get("title"));
        assertEquals("feature", body.get("head"));
        assertEquals("main", body.get("base"));
        assertEquals("approved", body.get("body"));
    }

    @Test
    void omitsAuthorizationHeaderWhenTokenIsBlank() {
        PatchPipelineProperties properties = new PatchPipelineProperties();
        properties.setGithubToken(" ");
        Fixture fixture = new Fixture(properties, "https://github.com/acme/app/pull/1");

        fixture.facade.createPullRequest("acme", "app", "head", "main", "title", "body");

        verify(fixture.builder, never()).defaultHeader(eq(HttpHeaders.AUTHORIZATION), anyString());
    }

    @Test
    void omitsAuthorizationHeaderWhenTokenIsNull() {
        PatchPipelineProperties properties = new PatchPipelineProperties();
        properties.setGithubToken(null);
        Fixture fixture = new Fixture(properties, "https://github.com/acme/app/pull/1");

        assertEquals("https://github.com/acme/app/pull/1",
                fixture.facade.createPullRequest("acme", "app", "head", "main", "title", "body"));
        verify(fixture.builder, never()).defaultHeader(eq(HttpHeaders.AUTHORIZATION), anyString());
    }

    @Test
    void rejectsSuccessfulResponseWithoutPullRequestUrl() {
        Fixture fixture = new Fixture(new PatchPipelineProperties(), " ");

        assertThrows(IllegalStateException.class,
                () -> fixture.facade.createPullRequest("acme", "app", "head", "main", "title", "body"));
    }

    @Test
    void rejectsSuccessfulResponseWithNullPullRequestUrl() {
        Fixture fixture = new Fixture(new PatchPipelineProperties(), "placeholder");
        when(fixture.urlNode.asString()).thenReturn(null);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> fixture.facade.createPullRequest("acme", "app", "head", "main", "title", "body"));

        assertEquals("GitHub did not return a pull request URL and number.", error.getMessage());
    }

    @Test
    void rejectsEmptyResponseAndPropagatesHttpFailure() {
        Fixture empty = new Fixture(new PatchPipelineProperties(), null);
        assertThrows(IllegalStateException.class,
                () -> empty.facade.createPullRequest("acme", "app", "head", "main", "title", "body"));

        Fixture failure = new Fixture(new PatchPipelineProperties(), null);
        when(failure.response.body(JsonNode.class))
                .thenThrow(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.FORBIDDEN, "forbidden", HttpHeaders.EMPTY, null, null));
        assertThrows(HttpClientErrorException.class,
                () -> failure.facade.createPullRequest("acme", "app", "head", "main", "title", "body"));
    }

    @Test
    void propagatesServerSideHttpFailure() {
        Fixture fixture = new Fixture(new PatchPipelineProperties(), null);
        when(fixture.response.body(JsonNode.class))
                .thenThrow(HttpServerErrorException.create(
                        org.springframework.http.HttpStatus.BAD_GATEWAY, "bad gateway", HttpHeaders.EMPTY, null, null));

        HttpServerErrorException error = assertThrows(HttpServerErrorException.class,
                () -> fixture.facade.createPullRequest("acme", "app", "head", "main", "title", "body"));

        assertEquals(org.springframework.http.HttpStatus.BAD_GATEWAY, error.getStatusCode());
    }

    private static final class Fixture {
        private final RestClient.Builder builder = mock(RestClient.Builder.class, RETURNS_SELF);
        private final RestClient client = mock(RestClient.class);
        private final RestClient.RequestBodyUriSpec post = mock(RestClient.RequestBodyUriSpec.class);
        private final RestClient.RequestBodySpec request = mock(RestClient.RequestBodySpec.class);
        private final RestClient.ResponseSpec response = mock(RestClient.ResponseSpec.class);
        private final JsonNode json;
        private final JsonNode urlNode;
        private final GitHubPullRequestClient facade;

        private Fixture(PatchPipelineProperties properties, String url) {
            json = url == null ? null : mock(JsonNode.class);
            urlNode = url == null ? null : mock(JsonNode.class);
            if (json != null) {
                JsonNode numberNode = mock(JsonNode.class);
                when(json.path("html_url")).thenReturn(urlNode);
                when(json.path("number")).thenReturn(numberNode);
                when(urlNode.asString()).thenReturn(url);
                when(numberNode.isNumber()).thenReturn(true);
                when(numberNode.asInt()).thenReturn(42);
            }
            when(builder.build()).thenReturn(client);
            when(client.post()).thenReturn(post);
            when(post.uri(anyString(), any(Object[].class))).thenReturn(request);
            when(request.body(any(Object.class))).thenReturn(request);
            when(request.retrieve()).thenReturn(response);
            when(response.body(JsonNode.class)).thenReturn(json);
            facade = new GitHubPullRequestClient(builder, properties);
        }
    }

    private static int timeoutMillis(SimpleClientHttpRequestFactory factory, String fieldName)
            throws ReflectiveOperationException {
        Field field = SimpleClientHttpRequestFactory.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.getInt(factory);
    }
}
