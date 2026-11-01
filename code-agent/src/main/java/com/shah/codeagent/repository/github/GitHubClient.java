package com.shah.codeagent.repository.github;

import java.util.List;

public interface GitHubClient {
    RepositoryMetadata getRepository(String owner, String repository);

    ScanSnapshot discoverFindings(String owner, String repository, String revisionHint);

    record RepositoryMetadata(String owner, String name, String defaultBranch, boolean canRead, boolean canPush) {
    }

    record ScanSnapshot(String revision, String branch, List<RawFinding> findings) {
    }

    record RawFinding(String ruleId, String title, String description, String filePath, String severity,
                      String confidence, String evidence, String source, String externalFingerprint,
                      Integer lineNumber) {
        public RawFinding(String ruleId, String title, String description, String filePath, String severity,
                          String confidence, String evidence, String source, String externalFingerprint) {
            this(ruleId, title, description, filePath, severity, confidence, evidence, source,
                    externalFingerprint, null);
        }
    }
}
