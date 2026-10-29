package com.shah.codeagent.issue.domain;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("code_issues")
@CompoundIndex(name = "issue_dedupe_unique", def = "{'repositoryId':1,'sourceRevision':1,'filePath':1,'ruleId':1,'fingerprint':1}", unique = true)
public class CodeIssue {
    @Id
    private String id;
    private String repositoryId;
    private String sourceRevision;
    private String ruleId;
    private String title;
    private String description;
    private String filePath;
    private IssueSeverity severity;
    private String confidence;
    private String evidence;
    private String source;
    private String fingerprint;
    private Instant firstDiscoveredAt;
    private Instant lastDiscoveredAt;
    private int occurrenceCount;
    private String status;
    @Version
    private Long version;

    public CodeIssue() {
    }

    public CodeIssue(String repositoryId, String sourceRevision, String ruleId, String title, String description,
                     String filePath, IssueSeverity severity, String confidence, String evidence, String source,
                     String fingerprint, Instant now) {
        this.repositoryId = repositoryId;
        this.sourceRevision = sourceRevision;
        this.ruleId = ruleId;
        this.title = title;
        this.description = description;
        this.filePath = filePath;
        this.severity = severity;
        this.confidence = confidence;
        this.evidence = evidence;
        this.source = source;
        this.fingerprint = fingerprint;
        this.firstDiscoveredAt = now;
        this.lastDiscoveredAt = now;
        this.occurrenceCount = 1;
        this.status = "OPEN";
    }

    public String getId() {
        return id;
    }

    public String getRepositoryId() {
        return repositoryId;
    }

    public String getSourceRevision() {
        return sourceRevision;
    }

    public String getRuleId() {
        return ruleId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getFilePath() {
        return filePath;
    }

    public IssueSeverity getSeverity() {
        return severity;
    }

    public String getConfidence() {
        return confidence;
    }

    public String getEvidence() {
        return evidence;
    }

    public String getSource() {
        return source;
    }

    public String getFingerprint() {
        return fingerprint;
    }

    public Instant getFirstDiscoveredAt() {
        return firstDiscoveredAt;
    }

    public Instant getLastDiscoveredAt() {
        return lastDiscoveredAt;
    }

    public int getOccurrenceCount() {
        return occurrenceCount;
    }

    public String getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }

    public void recordOccurrence(Instant now) {
        this.lastDiscoveredAt = now;
        this.occurrenceCount++;
    }
}
