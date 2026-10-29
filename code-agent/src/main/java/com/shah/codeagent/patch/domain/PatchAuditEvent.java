package com.shah.codeagent.patch.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("patch_audit_events")
public class PatchAuditEvent {
    @Id
    private String id;
    @Indexed(name = "patch_audit_job_idx")
    private String jobId;
    private String proposalId;
    private String actor;
    private String event;
    private String patchHash;
    private String detail;
    @Indexed(name = "patch_audit_time_idx")
    private Instant occurredAt;

    public PatchAuditEvent() {
    }

    public PatchAuditEvent(String jobId, String proposalId, String actor, String event, String patchHash, String detail, Instant occurredAt) {
        this.jobId = jobId;
        this.proposalId = proposalId;
        this.actor = actor;
        this.event = event;
        this.patchHash = patchHash;
        this.detail = detail;
        this.occurredAt = occurredAt;
    }

    public String getId() {
        return id;
    }

    public String getJobId() {
        return jobId;
    }

    public String getProposalId() {
        return proposalId;
    }

    public String getActor() {
        return actor;
    }

    public String getEvent() {
        return event;
    }

    public String getPatchHash() {
        return patchHash;
    }

    public String getDetail() {
        return detail;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
