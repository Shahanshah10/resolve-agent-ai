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
    private Integer lineNumber;
    private Instant firstDiscoveredAt;
    private Instant lastDiscoveredAt;
    private int occurrenceCount;
    private String status;
    private String reviewDecision = "EXCLUDE";
    private String reviewComment;
    private String reviewedBy;
    private Instant reviewedAt;
    private String reviewBatchId;
    private String pullRequestId;
    private Integer pullRequestNumber;
    private String pullRequestUrl;
    private String pullRequestStatus;
    private String mergeCommitSha;
    private Instant mergedAt;
    @Version
    private Long version;

    public CodeIssue() {
    }

    public CodeIssue(String repositoryId, String sourceRevision, String ruleId, String title, String description,
                     String filePath, IssueSeverity severity, String confidence, String evidence, String source,
                     String fingerprint, Instant now) {
        this(repositoryId, sourceRevision, ruleId, title, description, filePath, severity, confidence,
                evidence, source, fingerprint, null, now);
    }

    public CodeIssue(String repositoryId, String sourceRevision, String ruleId, String title, String description,
                     String filePath, IssueSeverity severity, String confidence, String evidence, String source,
                     String fingerprint, Integer lineNumber, Instant now) {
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
        this.lineNumber = lineNumber;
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

    public Integer getLineNumber() {
        return lineNumber;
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

    public String getReviewDecision() {
        return reviewDecision;
    }

    public String getReviewComment() {
        return reviewComment;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public String getReviewBatchId() {
        return reviewBatchId;
    }

    public String getPullRequestId() {
        return pullRequestId;
    }

    public Integer getPullRequestNumber() {
        return pullRequestNumber;
    }

    public String getPullRequestUrl() {
        return pullRequestUrl;
    }

    public String getPullRequestStatus() {
        return pullRequestStatus;
    }

    public String getMergeCommitSha() {
        return mergeCommitSha;
    }

    public Instant getMergedAt() {
        return mergedAt;
    }

    public boolean isLocked() {
        return pullRequestId != null;
    }

    public Long getVersion() {
        return version;
    }

    public void recordOccurrence(Instant now) {
        this.lastDiscoveredAt = now;
        this.occurrenceCount++;
    }
}
