package com.shah.codeagent.domain;

import com.shah.codeagent.approval.api.ApprovalResponse;
import com.shah.codeagent.approval.api.CreatePatchProposalRequest;
import com.shah.codeagent.approval.api.DecideApprovalRequest;
import com.shah.codeagent.approval.config.ApprovalProperties;
import com.shah.codeagent.approval.domain.ApprovalAuditEvent;
import com.shah.codeagent.approval.domain.ApprovalDecision;
import com.shah.codeagent.approval.domain.ApprovalRequest;
import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.config.CodeAgentProperties;
import com.shah.codeagent.issue.api.DiscoveryReportRequest;
import com.shah.codeagent.issue.domain.CodeIssue;
import com.shah.codeagent.issue.domain.IssueSeverity;
import com.shah.codeagent.patch.config.PatchPipelineProperties;
import com.shah.codeagent.patch.domain.PatchAuditEvent;
import com.shah.codeagent.patch.domain.PatchValidationJob;
import com.shah.codeagent.repository.api.RegisterRepositoryRequest;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.scan.RepositoryScan;
import com.shah.codeagent.scan.ScanJob;
import com.shah.codeagent.scan.ScanJobStatus;
import com.shah.codeagent.security.audit.SecurityAuditEvent;
import com.shah.codeagent.security.ratelimit.RateLimitProperties;
import com.shah.codeagent.webhook.domain.WebhookDelivery;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DomainModelTests {
    private static final Instant NOW = Instant.parse("2025-01-02T03:04:05Z");

    @Test
    void approvalRequestExposesInitialAndDecidedState() {
        ApprovalRequest request = new ApprovalRequest("proposal", "reviewer", "r@example.com",
                "token-hash", "patch-hash", NOW.plusSeconds(60), NOW);
        assertNull(request.getId());
        assertEquals("proposal", request.getProposalId());
        assertEquals("reviewer", request.getReviewerUsername());
        assertEquals("r@example.com", request.getReviewerEmail());
        assertEquals("token-hash", request.getTokenHash());
        assertEquals("patch-hash", request.getPatchHash());
        assertEquals(NOW.plusSeconds(60), request.getExpiresAt());
        assertEquals("PENDING", request.getStatus());
        assertNull(request.getDecision());
        assertEquals(NOW, request.getCreatedAt());
        assertNull(request.getUsedAt());
        assertNull(request.getDecidedAt());
        assertNull(request.getDecisionComment());
        assertNull(request.getVersion());

        request.decide(ApprovalDecision.APPROVE, "looks good", NOW);
        assertEquals("DECIDED", request.getStatus());
        assertEquals(ApprovalDecision.APPROVE, request.getDecision());
        assertEquals("looks good", request.getDecisionComment());
        assertEquals(NOW, request.getUsedAt());
        assertEquals(NOW, request.getDecidedAt());
    }

    @Test
    void approvalAuditEventRetainsAllFields() {
        ApprovalAuditEvent event = new ApprovalAuditEvent("approval", "proposal", "reviewer",
                "r@example.com", "hash", ApprovalDecision.REJECT, "rejected", NOW);
        assertNull(event.getId());
        assertEquals("approval", event.getApprovalRequestId());
        assertEquals("proposal", event.getProposalId());
        assertEquals("reviewer", event.getReviewerUsername());
        assertEquals("r@example.com", event.getReviewerEmail());
        assertEquals("hash", event.getPatchHash());
        assertEquals(ApprovalDecision.REJECT, event.getDecision());
        assertEquals("rejected", event.getComment());
        assertEquals(NOW, event.getOccurredAt());
    }

    @Test
    void patchProposalRetainsSuppliedValuesAndInitialStatus() {
        PatchProposal proposal = new PatchProposal("repo", "fix", "diff", "hash", "author", NOW);
        assertNull(proposal.getId());
        assertEquals("repo", proposal.getRepositoryId());
        assertEquals("fix", proposal.getTitle());
        assertEquals("diff", proposal.getPatchContent());
        assertEquals("hash", proposal.getPatchHash());
        assertEquals("author", proposal.getCreatedBy());
        assertEquals(NOW, proposal.getCreatedAt());
        assertEquals("PENDING_APPROVAL", proposal.getStatus());
        assertNull(proposal.getVersion());
        proposal.setStatus("APPROVED");
        assertEquals("APPROVED", proposal.getStatus());
    }

    @Test
    void approvalResponseMapsRequestFields() {
        ApprovalRequest request = new ApprovalRequest("proposal", "reviewer", "r@example.com",
                "token-hash", "patch-hash", NOW.plusSeconds(60), NOW);
        request.decide(ApprovalDecision.APPROVE, "ok", NOW);
        ApprovalResponse response = ApprovalResponse.from(request);
        assertNull(response.approvalId());
        assertEquals("proposal", response.proposalId());
        assertEquals("reviewer", response.reviewerUsername());
        assertEquals("DECIDED", response.status());
        assertEquals(ApprovalDecision.APPROVE, response.decision());
        assertEquals("patch-hash", response.patchHash());
        assertEquals(NOW.plusSeconds(60), response.expiresAt());
        assertEquals(NOW, response.decidedAt());
    }

    @Test
    void patchValidationJobCoversQueuedValidatingSuccessAndFailureStates() {
        PatchValidationJob job = new PatchValidationJob("proposal", "hash", "actor", NOW);
        assertNull(job.getId());
        assertEquals("proposal", job.getProposalId());
        assertEquals("hash", job.getApprovedPatchHash());
        assertEquals("actor", job.getRequestedBy());
        assertEquals(NOW, job.getCreatedAt());
        assertEquals("QUEUED", job.getStatus());
        assertNull(job.getBranchName());
        assertNull(job.getPullRequestUrl());
        assertNull(job.getFailureCode());
        assertNull(job.getFailureMessage());
        assertNull(job.getStartedAt());
        assertNull(job.getFinishedAt());
        assertEquals(0, job.getAttempts());

        job.start(NOW);
        assertEquals("VALIDATING", job.getStatus());
        assertEquals(NOW, job.getStartedAt());
        assertEquals(1, job.getAttempts());
        job.failed("failed", null, NOW);
        assertEquals("FAILED", job.getStatus());
        assertEquals("failed", job.getFailureCode());
        assertEquals("Unspecified failure", job.getFailureMessage());
        assertEquals(NOW, job.getFinishedAt());
        job.start(NOW.plusSeconds(1));
        job.passed("branch", "url", NOW.plusSeconds(2));
        assertEquals("PULL_REQUEST_CREATED", job.getStatus());
        assertEquals(2, job.getAttempts());
        assertEquals("branch", job.getBranchName());
        assertEquals("url", job.getPullRequestUrl());
        assertNull(job.getFailureCode());
        assertNull(job.getFailureMessage());

        PatchValidationJob longFailure = new PatchValidationJob("p", "h", "u", NOW);
        longFailure.failed("failure", "x".repeat(501), NOW);
        assertEquals(500, longFailure.getFailureMessage().length());
    }

    @Test
    void patchAuditEventRetainsFields() {
        PatchAuditEvent event = new PatchAuditEvent("job", "proposal", "actor", "event",
                "hash", "detail", NOW);
        assertNull(event.getId());
        assertEquals("job", event.getJobId());
        assertEquals("proposal", event.getProposalId());
        assertEquals("actor", event.getActor());
        assertEquals("event", event.getEvent());
        assertEquals("hash", event.getPatchHash());
        assertEquals("detail", event.getDetail());
        assertEquals(NOW, event.getOccurredAt());
    }

    @Test
    void issueSeverityMapsAliasesAndUnknownValues() {
        assertEquals(IssueSeverity.UNKNOWN, IssueSeverity.from(null));
        assertEquals(IssueSeverity.CRITICAL, IssueSeverity.from(" CRITICAL "));
        assertEquals(IssueSeverity.HIGH, IssueSeverity.from("high"));
        assertEquals(IssueSeverity.HIGH, IssueSeverity.from("error"));
        assertEquals(IssueSeverity.MEDIUM, IssueSeverity.from("medium"));
        assertEquals(IssueSeverity.MEDIUM, IssueSeverity.from("moderate"));
        assertEquals(IssueSeverity.MEDIUM, IssueSeverity.from("warning"));
        assertEquals(IssueSeverity.LOW, IssueSeverity.from("low"));
        assertEquals(IssueSeverity.INFO, IssueSeverity.from("info"));
        assertEquals(IssueSeverity.INFO, IssueSeverity.from("note"));
        assertEquals(IssueSeverity.UNKNOWN, IssueSeverity.from("other"));
    }

    @Test
    void codeIssueRetainsValuesAndOccurrenceProgression() {
        CodeIssue issue = new CodeIssue("repo", "revision", "rule", "title", "description",
                "src/A.java", IssueSeverity.HIGH, "high", "evidence", "scanner", "fingerprint", NOW);
        assertNull(issue.getId());
        assertEquals("repo", issue.getRepositoryId());
        assertEquals("revision", issue.getSourceRevision());
        assertEquals("rule", issue.getRuleId());
        assertEquals("title", issue.getTitle());
        assertEquals("description", issue.getDescription());
        assertEquals("src/A.java", issue.getFilePath());
        assertEquals(IssueSeverity.HIGH, issue.getSeverity());
        assertEquals("high", issue.getConfidence());
        assertEquals("evidence", issue.getEvidence());
        assertEquals("scanner", issue.getSource());
        assertEquals("fingerprint", issue.getFingerprint());
        assertEquals(NOW, issue.getFirstDiscoveredAt());
        assertEquals(NOW, issue.getLastDiscoveredAt());
        assertEquals(1, issue.getOccurrenceCount());
        assertEquals("OPEN", issue.getStatus());
        issue.recordOccurrence(NOW.plusSeconds(1));
        assertEquals(2, issue.getOccurrenceCount());
        assertEquals(NOW.plusSeconds(1), issue.getLastDiscoveredAt());
    }

    @Test
    void repositoryRegistrationCanBeUpdated() {
        RepositoryRegistration repository = new RepositoryRegistration("url", "owner", "repo",
                "main", true, "cron", NOW);
        assertNull(repository.getId());
        assertEquals("url", repository.getCanonicalUrl());
        assertEquals("owner", repository.getOwner());
        assertEquals("repo", repository.getName());
        assertEquals("main", repository.getDefaultBranch());
        assertTrue(repository.isActive());
        assertEquals("cron", repository.getScanScheduleCron());
        assertEquals(NOW, repository.getCreatedAt());
        assertEquals(NOW, repository.getUpdatedAt());
        assertNull(repository.getLastScheduledScanAt());
        assertNull(repository.getVersion());
        repository.setDefaultBranch("trunk");
        repository.setLastScheduledScanAt(NOW.plusSeconds(60));
        repository.setActive(false);
        assertEquals("trunk", repository.getDefaultBranch());
        assertFalse(repository.isActive());
        assertEquals(NOW.plusSeconds(60), repository.getLastScheduledScanAt());
        assertTrue(repository.getUpdatedAt().compareTo(NOW) >= 0);
    }

    @Test
    void repositoryScanTracksCompletionAndFailure() {
        RepositoryScan scan = new RepositoryScan("repo", "job", NOW);
        assertNull(scan.getId());
        assertEquals("repo", scan.getRepositoryId());
        assertEquals("job", scan.getJobId());
        assertEquals("RUNNING", scan.getStatus());
        assertEquals(NOW, scan.getStartedAt());
        assertEquals(0, scan.getFindingsDiscovered());
        assertNull(scan.getRevision());
        assertNull(scan.getBranch());
        assertNull(scan.getCompletedAt());
        assertNull(scan.getFailureCode());
        scan.complete("sha", "main", 4, NOW.plusSeconds(10));
        assertEquals("COMPLETED", scan.getStatus());
        assertEquals("sha", scan.getRevision());
        assertEquals("main", scan.getBranch());
        assertEquals(4, scan.getFindingsDiscovered());
        assertEquals(NOW.plusSeconds(10), scan.getCompletedAt());
        scan.fail("ERROR", NOW.plusSeconds(11));
        assertEquals("FAILED", scan.getStatus());
        assertEquals("ERROR", scan.getFailureCode());
        assertEquals(NOW.plusSeconds(11), scan.getCompletedAt());
    }

    @Test
    void scanJobTracksRetryCompletionFailureAndStatusEnum() {
        ScanJob job = new ScanJob("repo", "key", "manual", "revision", NOW);
        assertNull(job.getId());
        assertEquals("repo", job.getRepositoryId());
        assertEquals("key", job.getIdempotencyKey());
        assertEquals("manual", job.getTrigger());
        assertEquals("revision", job.getRevisionHint());
        assertEquals(ScanJobStatus.PENDING, job.getStatus());
        assertEquals(0, job.getAttempts());
        assertEquals(NOW, job.getCreatedAt());
        assertEquals(NOW, job.getUpdatedAt());
        assertNull(job.getLockedUntil());
        assertNull(job.getRetryAfter());
        assertNull(job.getWorkerId());
        assertNull(job.getErrorCode());
        assertNull(job.getErrorMessage());
        assertNull(job.getScanId());
        assertNull(job.getVersion());
        job.setRetry(NOW.plusSeconds(5));
        assertEquals(ScanJobStatus.PENDING, job.getStatus());
        assertEquals(NOW.plusSeconds(5), job.getRetryAfter());
        job.markCompleted("scan");
        assertEquals(ScanJobStatus.COMPLETED, job.getStatus());
        assertEquals("scan", job.getScanId());
        assertNull(job.getRetryAfter());
        job.markFailed("ERROR", "failure");
        assertEquals(ScanJobStatus.FAILED, job.getStatus());
        assertEquals("ERROR", job.getErrorCode());
        assertEquals("failure", job.getErrorMessage());
        assertArrayEquals(ScanJobStatus.values(), new ScanJobStatus[]{
                ScanJobStatus.PENDING, ScanJobStatus.PROCESSING, ScanJobStatus.COMPLETED,
                ScanJobStatus.FAILED, ScanJobStatus.CANCELLED});
    }

    @Test
    void webhookAndSecurityAuditEventsExposeAllFields() {
        WebhookDelivery delivery = new WebhookDelivery("delivery", "push", "repo", "accepted", NOW);
        assertNull(delivery.getId());
        assertEquals("delivery", delivery.getDeliveryId());
        assertEquals("push", delivery.getEventType());
        assertEquals("repo", delivery.getRepositoryId());
        assertEquals("accepted", delivery.getOutcome());
        assertEquals(NOW, delivery.getReceivedAt());

        SecurityAuditEvent audit = new SecurityAuditEvent(NOW, "user", "POST", "/path", 201,
                "127.0.0.1", 23, "request");
        assertNull(audit.getId());
        assertEquals(NOW, audit.getOccurredAt());
        assertEquals("user", audit.getUsername());
        assertEquals("POST", audit.getMethod());
        assertEquals("/path", audit.getPath());
        assertEquals(201, audit.getStatus());
        assertEquals("127.0.0.1", audit.getRemoteAddress());
        assertEquals(23, audit.getDurationMillis());
        assertEquals("request", audit.getRequestId());
    }

    @Test
    void propertyBeansAndRequestRecordsExposeConfiguredValues() {
        PatchPipelineProperties patch = new PatchPipelineProperties();
        patch.setGithubToken("token");
        patch.setSandboxImage("image");
        patch.setSandboxTimeout(Duration.ofSeconds(2));
        patch.setGitTimeout(Duration.ofSeconds(3));
        patch.setBaseUrl("url");
        patch.setMemoryMb(128);
        patch.setCpuCount(1);
        patch.setPidsLimit(5);
        patch.setMaxPatchBytes(99);
        patch.setBranchPrefix("branch/");
        assertEquals("token", patch.getGithubToken());
        assertEquals("image", patch.getSandboxImage());
        assertEquals(Duration.ofSeconds(2), patch.getSandboxTimeout());
        assertEquals(Duration.ofSeconds(3), patch.getGitTimeout());
        assertEquals("url", patch.getBaseUrl());
        assertEquals(128, patch.getMemoryMb());
        assertEquals(1, patch.getCpuCount());
        assertEquals(5, patch.getPidsLimit());
        assertEquals(99, patch.getMaxPatchBytes());
        assertEquals("branch/", patch.getBranchPrefix());

        RateLimitProperties limits = new RateLimitProperties();
        limits.setRequestsPerMinute(10);
        limits.setWebhookRequestsPerMinute(20);
        limits.setMaxTrackedClients(100);
        assertEquals(10, limits.getRequestsPerMinute());
        assertEquals(20, limits.getWebhookRequestsPerMinute());
        assertEquals(100, limits.getMaxTrackedClients());

        CodeAgentProperties codeAgent = new CodeAgentProperties("database");
        assertEquals("database", codeAgent.expectedMongoDatabase());
        ApprovalProperties approvals = new ApprovalProperties(null, null, null);
        assertEquals(Duration.ofHours(24), approvals.tokenTtl());
        assertEquals("http://localhost:8080", approvals.publicBaseUrl());
        assertTrue(approvals.reviewerDirectory().isEmpty());

        CreatePatchProposalRequest create = new CreatePatchProposalRequest("repo", "title", "patch");
        assertEquals("repo", create.repositoryId());
        assertEquals("title", create.title());
        assertEquals("patch", create.patchContent());
        DecideApprovalRequest decision = new DecideApprovalRequest("token", ApprovalDecision.APPROVE, "comment");
        assertEquals("token", decision.token());
        assertEquals(ApprovalDecision.APPROVE, decision.decision());
        assertEquals("comment", decision.comment());
        RegisterRepositoryRequest registration = new RegisterRepositoryRequest("url", "0 * * * * *", true);
        assertEquals("url", registration.url());
        assertEquals("0 * * * * *", registration.scanScheduleCron());
        assertTrue(registration.active());
        DiscoveryReportRequest report = new DiscoveryReportRequest("scanner", "revision",
                List.of(new DiscoveryReportRequest.FindingInput("rule", "title", "description",
                        "A.java", "high", "high", "evidence", "fingerprint")));
        assertEquals("scanner", report.source());
        assertEquals("revision", report.revision());
        assertEquals(1, report.findings().size());
        DiscoveryReportRequest.FindingInput finding = report.findings().getFirst();
        assertEquals("rule", finding.ruleId());
        assertEquals("title", finding.title());
        assertEquals("description", finding.description());
        assertEquals("A.java", finding.filePath());
        assertEquals("high", finding.severity());
        assertEquals("high", finding.confidence());
        assertEquals("evidence", finding.evidence());
        assertEquals("fingerprint", finding.fingerprint());
    }
}
