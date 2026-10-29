package com.shah.codeagent.discovery;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;
import java.util.HexFormat;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import com.shah.codeagent.issue.domain.CodeIssue;
import com.shah.codeagent.issue.domain.IssueSeverity;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.issue.service.IssueDiscoveryService;
import com.shah.codeagent.repository.github.GitHubClient.RawFinding;

class IssueDiscoveryServiceTests {

    @Test
    void normalizesAndPersistsSecurityFinding() {
        CodeIssueRepository store = mock(CodeIssueRepository.class);
        when(store.findByRepositoryIdAndSourceRevisionAndFilePathAndRuleIdAndFingerprint(any(), any(), any(), any(), any())).thenReturn(Optional.empty());
        when(store.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var service = new IssueDiscoveryService(store);
        service.persistFindings("repo-1", "abc123", java.util.List.of(new RawFinding("java/sql-injection", "SQL injection", "unsafe query", "src/A.java", "high", "high", "tainted input", "code-scanning", "")));
        ArgumentCaptor<CodeIssue> captor = ArgumentCaptor.forClass(CodeIssue.class);
        verify(store).save(captor.capture());
        CodeIssue issue = captor.getValue();
        assertEquals(IssueSeverity.HIGH, issue.getSeverity());
        assertEquals("src/A.java", issue.getFilePath());
        assertEquals("abc123", issue.getSourceRevision());
        assertEquals(64, issue.getFingerprint().length());
        assertEquals("OPEN", issue.getStatus());
    }

    @Test
    void incrementsOccurrenceForDuplicateFingerprintAtSameRevision() {
        CodeIssueRepository store = mock(CodeIssueRepository.class);
        CodeIssue issue = new CodeIssue("repo-1", "abc", "rule", "title", "desc", "A.java", IssueSeverity.LOW, "low", "evidence", "test", "fingerprint", java.time.Instant.now());
        when(store.findByRepositoryIdAndSourceRevisionAndFilePathAndRuleIdAndFingerprint(
                anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(Optional.of(issue));
        var service = new IssueDiscoveryService(store);
        service.persistFindings("repo-1", "abc", java.util.List.of(new RawFinding("rule", "title", "desc", "A.java", "low", "low", "evidence", "test", "fingerprint")));
        assertEquals(2, issue.getOccurrenceCount());
        verify(store).save(issue);
    }

    @Test
    void rejectsPathTraversalBeforeWritingAnyFinding() {
        CodeIssueRepository store = mock(CodeIssueRepository.class);
        var service = new IssueDiscoveryService(store);
        assertThrows(IllegalArgumentException.class, () -> service.persistFindings("repo-1", "abc", java.util.List.of(
                new RawFinding("rule", "safe", "", "src/A.java", "low", "low", "", "test", ""),
                new RawFinding("rule", "unsafe", "", "../secrets.txt", "high", "high", "", "test", ""))));
        verifyNoInteractions(store);
    }

    @Test
    void normalizesExternalFingerprintsAndBoundsUntrustedText() throws Exception {
        CodeIssueRepository store = mock(CodeIssueRepository.class);
        when(store.findByRepositoryIdAndSourceRevisionAndFilePathAndRuleIdAndFingerprint(
                anyString(), anyString(), anyString(), anyString(), anyString())).thenReturn(Optional.empty());
        when(store.save(any())).thenAnswer(inv -> inv.getArgument(0));
        String externalFingerprint = "external-value";

        new IssueDiscoveryService(store).persistFindings("repo", "revision", java.util.List.of(
                new RawFinding(null, " title\u0000 ", "d".repeat(8_100), "src\\file.java", null,
                        null, null, null, " " + externalFingerprint + " ")));

        ArgumentCaptor<CodeIssue> captor = ArgumentCaptor.forClass(CodeIssue.class);
        verify(store).save(captor.capture());
        CodeIssue issue = captor.getValue();
        String expectedFingerprint = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(externalFingerprint.getBytes(StandardCharsets.UTF_8)));
        assertEquals(expectedFingerprint, issue.getFingerprint());
        assertEquals("unclassified", issue.getRuleId());
        assertEquals("title", issue.getTitle());
        assertEquals(8_000, issue.getDescription().length());
        assertEquals("src/file.java", issue.getFilePath());
        assertEquals("unknown", issue.getConfidence());
        assertEquals("unknown", issue.getSource());
    }

    @Test
    void catchesConcurrentDuplicateAndUpdatesWinnerWhenFound() {
        CodeIssueRepository store = mock(CodeIssueRepository.class);
        CodeIssue winner = new CodeIssue("repo", "revision", "rule", "title", "", "file.java",
                IssueSeverity.LOW, "low", "", "scanner", "fingerprint", java.time.Instant.now());
        when(store.findByRepositoryIdAndSourceRevisionAndFilePathAndRuleIdAndFingerprint(
                anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty(), Optional.of(winner));
        when(store.save(any())).thenThrow(new DuplicateKeyException("race"))
                .thenAnswer(inv -> inv.getArgument(0));

        int updated = new IssueDiscoveryService(store).persistFindings("repo", "revision", java.util.List.of(
                new RawFinding("rule", "title", "", "file.java", "low", "low", "", "scanner", "fingerprint")));

        assertEquals(0, updated);
        assertEquals(2, winner.getOccurrenceCount());
        verify(store, times(2)).save(any(CodeIssue.class));
    }

    @Test
    void rejectsAbsoluteDriveAndDotSegmentPaths() {
        IssueDiscoveryService service = new IssueDiscoveryService(mock(CodeIssueRepository.class));
        for (String path : java.util.List.of("/etc/passwd", "C:\\secrets.txt", "./file.java", "src/./file.java")) {
            assertThrows(IllegalArgumentException.class, () -> service.persistFindings("repo", "revision",
                    java.util.List.of(new RawFinding("rule", "title", "", path, "low", "low", "", "scanner", null))),
                    path);
        }
    }

}
