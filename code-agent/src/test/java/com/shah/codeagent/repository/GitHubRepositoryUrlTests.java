package com.shah.codeagent.repository;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import com.shah.codeagent.repository.domain.GitHubRepositoryUrl;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GitHubRepositoryUrlTests {
    @Test
    void canonicalizesSafeGitHubUrls() {
        var parsed = GitHubRepositoryUrl.parse("https://github.com/Shah/Sport-Management.git");
        assertEquals("Shah", parsed.owner());
        assertEquals("Sport-Management", parsed.repository());
        assertEquals("https://github.com/shah/sport-management", parsed.canonicalUrl());
    }

    @Test
    void rejectsSsrFAndCredentialTricks() {
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("http://github.com/a/b"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com.evil.example/a/b"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://user:secret@github.com/a/b"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/a/b?redirect=https://evil.example"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/a/b/c"));
    }

    @Test
    void acceptsWhitespaceAroundUrlAndOptionalGitSuffix() {
        var parsed = GitHubRepositoryUrl.parse("  HTTPS://GitHub.com/Owner/Repo.git  ");
        assertEquals("Owner", parsed.owner());
        assertEquals("Repo", parsed.repository());
        assertEquals("https://github.com/owner/repo", parsed.canonicalUrl());
    }

    @Test
    void rejectsMissingBlankAndOversizedInput() {
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse(null));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse(" \t "));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("x".repeat(501)));
    }

    @Test
    void rejectsMalformedUrlsAndDisallowedAuthorityComponents() {
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/has space/repo"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https:///owner/repo"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://user@github.com/owner/repo"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com:443/owner/repo"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/owner/repo#tag"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/owner/repo?x=1"));
    }

    @Test
    void rejectsEmptyEncodedAndPlatformSpecificPathParts() {
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/owner/"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/owner//repo"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/owner/repo%2Fname"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/owner/repo\\name"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/../repo"));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/owner/."));
        assertThrows(IllegalArgumentException.class, () -> GitHubRepositoryUrl.parse("https://github.com/owner/repo/extra"));
    }
}
