package com.shah.codeagent.issue.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import com.shah.codeagent.issue.domain.CodeIssue;
import com.shah.codeagent.issue.domain.IssueSeverity;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.repository.github.GitHubClient.RawFinding;

@Service
public class IssueDiscoveryService {
    private final CodeIssueRepository issues;

    public IssueDiscoveryService(CodeIssueRepository issues) {
        this.issues = issues;
    }

    public int persistFindings(String repositoryId, String revision, List<RawFinding> findings) {
        // Validate all paths before the first write to avoid partial ingestion on a malformed report.
        findings.forEach(finding -> safePath(finding.filePath()));
        int createdOrUpdated = 0;
        for (RawFinding raw : findings) {
            String path = safePath(raw.filePath());
            String rule = safeText(raw.ruleId(), "unclassified", 300);
            String fingerprint = raw.externalFingerprint() == null || raw.externalFingerprint().isBlank() ? sha256(repositoryId + "\n" + revision + "\n" + path + "\n" + rule + "\n" + safeText(raw.title(), "", 1000)) : sha256(raw.externalFingerprint().trim());
            var existing = issues.findByRepositoryIdAndSourceRevisionAndFilePathAndRuleIdAndFingerprint(repositoryId, revision, path, rule, fingerprint);
            if (existing.isPresent()) {
                CodeIssue issue = existing.get();
                issue.recordOccurrence(Instant.now());
                issues.save(issue);
                createdOrUpdated++;
                continue;
            }
            CodeIssue issue = new CodeIssue(repositoryId, revision, rule, safeText(raw.title(), "Untitled finding", 1000), safeText(raw.description(), "", 8000), path, IssueSeverity.from(raw.severity()), safeText(raw.confidence(), "unknown", 40), safeText(raw.evidence(), "", 4000), safeText(raw.source(), "unknown", 100), fingerprint, raw.lineNumber(), Instant.now());
            try {
                issues.save(issue);
                createdOrUpdated++;
            } catch (DuplicateKeyException race) {
                // Concurrent workers may discover the same finding. Unique index is the final idempotency barrier.
                issues.findByRepositoryIdAndSourceRevisionAndFilePathAndRuleIdAndFingerprint(repositoryId, revision, path, rule, fingerprint).ifPresent(found -> {
                    found.recordOccurrence(Instant.now());
                    issues.save(found);
                });
            }
        }
        return createdOrUpdated;
    }

    private static String safePath(String value) {
        String path = safeText(value, "unknown", 1000).replace('\\', '/');
        if (path.startsWith("/") || path.matches("^[A-Za-z]:.*") || java.util.Arrays.stream(path.split("/", -1)).anyMatch(part -> part.equals("..") || part.equals("."))) {
            throw new IllegalArgumentException("Finding filePath must be a normalized repository-relative path.");
        }
        return path;
    }

    private static String safeText(String value, String fallback, int max) {
        if (value == null || value.isBlank()) return fallback;
        String cleaned = value.replace('\u0000', ' ').trim();
        return cleaned.length() <= max ? cleaned : cleaned.substring(0, max);
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }
}
