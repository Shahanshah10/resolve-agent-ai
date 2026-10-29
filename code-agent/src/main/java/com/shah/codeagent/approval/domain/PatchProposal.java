package com.shah.codeagent.approval.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("patch_proposals")
public class PatchProposal {
    @Id
    private String id;
    @Indexed(name = "patch_proposals_repository_idx")
    private String repositoryId;
    private String issueId;
    private String sourceRevision;
    private String title;
    private String patchContent;
    @Indexed(name = "patch_proposals_hash_idx")
    private String patchHash;
    private String createdBy;
    private Instant createdAt;
    private String status;
    @Version
    private Long version;

    public PatchProposal() {
    }

    public PatchProposal(String repositoryId, String title, String patchContent, String patchHash, String createdBy, Instant now) {
        this(repositoryId, null, null, title, patchContent, patchHash, createdBy, now);
    }

    public PatchProposal(String repositoryId, String issueId, String sourceRevision, String title,
                         String patchContent, String patchHash, String createdBy, Instant now) {
        this.repositoryId = repositoryId;
        this.issueId = issueId;
        this.sourceRevision = sourceRevision;
        this.title = title;
        this.patchContent = patchContent;
        this.patchHash = patchHash;
        this.createdBy = createdBy;
        this.createdAt = now;
        this.status = "PENDING_APPROVAL";
    }

    public String getId() {
        return id;
    }

    public String getRepositoryId() {
        return repositoryId;
    }

    public String getIssueId() {
        return issueId;
    }

    public String getSourceRevision() {
        return sourceRevision;
    }

    public String getTitle() {
        return title;
    }

    public String getPatchContent() {
        return patchContent;
    }

    public String getPatchHash() {
        return patchHash;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
