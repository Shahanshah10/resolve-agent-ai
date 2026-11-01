package com.shah.codeagent.analysis.pmd;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.stereotype.Component;
import com.shah.codeagent.repository.github.GitHubClient.RawFinding;

@Component
public class PmdFindingMapper {
    public RawFinding map(PmdFinding finding, String repositoryId, String revision) {
        if (finding == null) throw new IllegalArgumentException("PMD finding is required.");
        String ruleId = "PMD:" + requireText(finding.ruleName(), "unclassified", 300);
        String path = requireText(finding.filePath(), "unknown", 1000);
        String evidence = finding.description() + " (" + path + ':' + finding.line() + ':' + finding.column() + ')';
        String fingerprint = sha256(repositoryId + '\n' + revision + '\n' + ruleId + '\n' + path + '\n'
                + finding.line() + '\n' + finding.column());
        return new RawFinding(ruleId, requireText(finding.ruleName(), "PMD finding", 1000),
                requireText(finding.description(), "", 8000), path, mapSeverity(finding.priority()),
                "high", evidence, "PMD", fingerprint, finding.line());
    }

    static String mapSeverity(String priority) {
        if (priority == null) return "low";
        return switch (priority.trim()) {
            case "1" -> "critical";
            case "2" -> "high";
            case "3" -> "medium";
            default -> "low";
        };
    }

    private static String requireText(String value, String fallback, int max) {
        if (value == null || value.isBlank()) return fallback;
        String cleaned = value.replace('\0', ' ').trim();
        return cleaned.length() <= max ? cleaned : cleaned.substring(0, max);
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
