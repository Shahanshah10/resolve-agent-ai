package com.shah.codeagent.approval.service;

import com.shah.codeagent.approval.config.ApprovalProperties;
import com.shah.codeagent.approval.domain.*;
import com.shah.codeagent.approval.persistence.*;
import org.springframework.dao.DuplicateKeyException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.lang.reflect.Field;
import java.time.Duration;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ApprovalWorkflowServiceTest {
    PatchProposalRepository proposals; ApprovalRequestRepository approvals; ApprovalAuditRepository audits;
    ApprovalEmailService emails; MongoTemplate mongo; ApprovalWorkflowService service;

    @BeforeEach void setup() {
        proposals = mock(PatchProposalRepository.class); approvals = mock(ApprovalRequestRepository.class);
        audits = mock(ApprovalAuditRepository.class); emails = mock(ApprovalEmailService.class); mongo = mock(MongoTemplate.class);
        ApprovalProperties props = new ApprovalProperties("reviewer=reviewer@example.com", Duration.ofHours(24), "http://localhost:8080");
        service = new ApprovalWorkflowService(proposals, approvals, audits, props, emails, mongo);
    }

    @Test void createsProposalBindsHashAndEmailsConfiguredReviewer() {
        when(proposals.save(any(PatchProposal.class))).thenAnswer(inv -> { PatchProposal p=inv.getArgument(0); setId(p,"proposal-1"); return p; });
        when(approvals.save(any(ApprovalRequest.class))).thenAnswer(inv -> { ApprovalRequest a=inv.getArgument(0); setId(a,"approval-1"); return a; });
        PatchProposal p = service.createProposal("repo-1", "issue-1", "abc123", "Fix null handling",
                "diff --git a/A.java b/A.java", "developer", "AI explanation", "Reviewer comment");
        assertEquals(64, p.getPatchHash().length());
        verify(emails).sendApprovalRequest(eq("reviewer@example.com"), eq("reviewer"), eq("proposal-1"),
                eq("Fix null handling"), eq(p.getPatchHash()), anyString(), eq("approval-1"), eq("Reviewer comment"));
    }

    @Test void aggregatesBatchProposalNotificationsIntoOneEmailPerReviewer() {
        AtomicInteger proposalIds = new AtomicInteger();
        AtomicInteger approvalIds = new AtomicInteger();
        when(proposals.save(any(PatchProposal.class))).thenAnswer(inv -> {
            PatchProposal proposal = inv.getArgument(0);
            setId(proposal, "proposal-" + proposalIds.incrementAndGet());
            return proposal;
        });
        when(approvals.save(any(ApprovalRequest.class))).thenAnswer(inv -> {
            ApprovalRequest approval = inv.getArgument(0);
            setId(approval, "approval-" + approvalIds.incrementAndGet());
            return approval;
        });

        ApprovalWorkflowService.ProposalNotificationBatch batch = service.newProposalNotificationBatch();
        service.createProposal("repo-1", "issue-1", "abc", "First fix", "patch-1",
                "developer", "explanation-1", "comment-1", batch);
        service.createProposal("repo-1", "issue-2", "abc", "Second fix", "patch-2",
                "developer", "explanation-2", "comment-2", batch);

        verify(emails, never()).sendApprovalRequest(anyString(), anyString(), anyString(), anyString(),
                anyString(), anyString(), anyString(), any());
        service.sendProposalNotifications(batch);
        verify(emails, times(1)).sendApprovalBatchRequest(eq("reviewer@example.com"), eq("reviewer"),
                argThat(items -> items.size() == 2
                        && items.stream().map(ApprovalEmailService.ApprovalEmailItem::proposalId).toList()
                        .equals(List.of("proposal-1", "proposal-2"))));
    }

    @Test void refusesUnknownReviewerBeforeConsumingToken() {
        when(approvals.findById("approval-1")).thenReturn(Optional.of(approval("reviewer", "reviewer@example.com", "hash", "patch-hash", "PENDING", null)));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.decide("approval-1", "raw-token", "intruder", ApprovalDecision.APPROVE, null));
        verify(mongo, never()).findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(ApprovalRequest.class));
    }

    @Test void refusesTokenThatDoesNotMatchStoredDigest() {
        when(approvals.findById("approval-1")).thenReturn(Optional.of(approval("reviewer", "reviewer@example.com", "not-the-token-hash", "patch-hash", "PENDING", null)));
        assertThrows(ApprovalWorkflowService.InvalidApprovalTokenException.class,
                () -> service.decide("approval-1", "wrong-token", "reviewer", ApprovalDecision.APPROVE, null));
        verify(mongo, never()).findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(ApprovalRequest.class));
    }

    @Test void returnsApprovalOnlyToConfiguredReviewerAndReportsMissingRequest() {
        when(approvals.findById("missing")).thenReturn(Optional.empty());
        assertThrows(ApprovalWorkflowService.ApprovalNotFoundException.class,
                () -> service.getApproval("missing", "reviewer"));

        ApprovalRequest owned = approval("reviewer", "reviewer@example.com", "hash", "patch", "PENDING", null);
        when(approvals.findById("approval-1")).thenReturn(Optional.of(owned));
        assertSame(owned, service.getApproval("approval-1", "reviewer"));

        ApprovalRequest unconfigured = approval("intruder", "intruder@example.com", "hash", "patch", "PENDING", null);
        when(approvals.findById("approval-1")).thenReturn(Optional.of(unconfigured));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.getApproval("approval-1", "intruder"));
    }

    @Test void exactRetryOfRecordedDecisionIsIdempotent() throws Exception {
        String rawToken = "a-valid-example-token";
        String tokenHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        String patch = "diff --git a/A.java b/A.java";
        String patchHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(patch.getBytes(StandardCharsets.UTF_8)));
        ApprovalRequest recorded = approval("reviewer", "reviewer@example.com", tokenHash, patchHash, "DECIDED", ApprovalDecision.APPROVE);
        PatchProposal proposal = new PatchProposal("repo-1", "title", patch, patchHash, "developer", Instant.now());
        setId(proposal, "proposal-1");
        when(approvals.findById("approval-1")).thenReturn(Optional.of(recorded));
        when(proposals.findById("proposal-1")).thenReturn(Optional.of(proposal));
        when(audits.existsByApprovalRequestId("approval-1")).thenReturn(true);
        when(approvals.findByProposalId("proposal-1")).thenReturn(List.of(recorded));

        ApprovalRequest result = service.decide("approval-1", rawToken, "reviewer", ApprovalDecision.APPROVE, null);

        assertSame(recorded, result);
        verify(mongo, never()).findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(ApprovalRequest.class));
        verify(proposals).save(proposal);
    }

    @Test void refusesProposalCreationWithoutReviewers() {
        ApprovalProperties props = new ApprovalProperties("", Duration.ofHours(1), "http://localhost");
        ApprovalWorkflowService emptyDirectoryService = new ApprovalWorkflowService(
                proposals, approvals, audits, props, emails, mongo);
        assertThrows(IllegalStateException.class,
                () -> emptyDirectoryService.createProposal("repo", "title", "patch", "developer"));
        verifyNoInteractions(proposals, approvals, audits, emails);
    }

    @Test void deniesApprovalWhenTokenIsAssignedToAnotherReviewer() {
        String rawToken = "valid-token";
        ApprovalRequest request = approval("another-reviewer", "reviewer@example.com",
                sha256(rawToken), "patch-hash", "PENDING", null);
        when(approvals.findById("approval-1")).thenReturn(Optional.of(request));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.decide("approval-1", rawToken, "reviewer", ApprovalDecision.APPROVE, null));
        verifyNoInteractions(mongo);
    }

    @Test void reportsMissingApprovalAndExpiredToken() {
        when(approvals.findById("missing")).thenReturn(Optional.empty());
        assertThrows(ApprovalWorkflowService.ApprovalNotFoundException.class,
                () -> service.decide("missing", "token", "reviewer", ApprovalDecision.APPROVE, null));

        ApprovalRequest expired = new ApprovalRequest("proposal-1", "reviewer", "reviewer@example.com",
                sha256("token"), "hash", Instant.now().minusSeconds(1), Instant.now().minusSeconds(10));
        setId(expired, "approval-1");
        when(approvals.findById("approval-1")).thenReturn(Optional.of(expired));
        assertThrows(ApprovalWorkflowService.ExpiredApprovalTokenException.class,
                () -> service.decide("approval-1", "token", "reviewer", ApprovalDecision.APPROVE, null));
        verifyNoInteractions(mongo);
    }

    @Test void reportsMissingOrChangedProposalBeforeAtomicDecision() {
        String rawToken = "valid-token";
        ApprovalRequest pending = approval("reviewer", "reviewer@example.com", sha256(rawToken),
                "expected-hash", "PENDING", null);
        when(approvals.findById("approval-1")).thenReturn(Optional.of(pending));
        when(proposals.findById("proposal-1")).thenReturn(Optional.empty());
        assertThrows(ApprovalWorkflowService.ProposalNotFoundException.class,
                () -> service.decide("approval-1", rawToken, "reviewer", ApprovalDecision.APPROVE, null));

        PatchProposal changed = new PatchProposal("repo", "title", "different patch", "different-hash",
                "developer", Instant.now());
        when(proposals.findById("proposal-1")).thenReturn(Optional.of(changed));
        assertThrows(ApprovalWorkflowService.ApprovalConflictException.class,
                () -> service.decide("approval-1", rawToken, "reviewer", ApprovalDecision.APPROVE, null));

        PatchProposal tampered = new PatchProposal("repo", "title", "changed content", "expected-hash",
                "developer", Instant.now());
        when(proposals.findById("proposal-1")).thenReturn(Optional.of(tampered));
        assertThrows(ApprovalWorkflowService.ApprovalConflictException.class,
                () -> service.decide("approval-1", rawToken, "reviewer", ApprovalDecision.APPROVE, null));
        verifyNoInteractions(mongo);
    }

    @Test void reportsAlreadyDecidedApprovalConflictWhenDecisionDiffers() {
        String rawToken = "valid-token";
        ApprovalRequest decided = approval("reviewer", "reviewer@example.com", sha256(rawToken),
                "hash", "DECIDED", ApprovalDecision.REJECT);
        when(approvals.findById("approval-1")).thenReturn(Optional.of(decided));
        assertThrows(ApprovalWorkflowService.ApprovalConflictException.class,
                () -> service.decide("approval-1", rawToken, "reviewer", ApprovalDecision.APPROVE, null));
        verifyNoInteractions(mongo);
        verifyNoInteractions(proposals);
    }

    @Test void completesApprovalAndRecordsAuditForBothDecisionOutcomes() {
        assertDecisionCompletesAndRefreshesStatus(ApprovalDecision.APPROVE, "APPROVED");
        setup();
        assertDecisionCompletesAndRefreshesStatus(ApprovalDecision.REJECT, "REJECTED");
    }

    @Test void concurrentSameDecisionRetryRepairsAuditAndRefreshesProposal() throws Exception {
        String rawToken = "a-valid-example-token";
        String patch = "diff --git a/A.java b/A.java";
        String patchHash = sha256(patch);
        ApprovalRequest recorded = approval("reviewer", "reviewer@example.com", sha256(rawToken),
                patchHash, "DECIDED", ApprovalDecision.APPROVE);
        PatchProposal proposal = new PatchProposal("repo-1", "title", patch, patchHash, "developer", Instant.now());
        setId(proposal, "proposal-1");
        when(approvals.findById("approval-1")).thenReturn(Optional.of(recorded));
        when(proposals.findById("proposal-1")).thenReturn(Optional.of(proposal));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(ApprovalRequest.class))).thenReturn(null);
        when(approvals.findByProposalId("proposal-1")).thenReturn(List.of(recorded));

        assertSame(recorded, service.decide("approval-1", rawToken, "reviewer",
                ApprovalDecision.APPROVE, "retry comment"));
        verify(audits).save(argThat(audit -> audit.getComment().equals("retry comment")));
        verify(proposals).save(argThat(value -> value.getStatus().equals("APPROVED")));
    }

    @Test void concurrentChangedDecisionRaisesConflict() throws Exception {
        String rawToken = "raw-token";
        String patch = "patch";
        String patchHash = sha256(patch);
        ApprovalRequest pending = approval("reviewer", "reviewer@example.com", sha256(rawToken),
                patchHash, "PENDING", null);
        PatchProposal proposal = new PatchProposal("repo", "title", patch, patchHash, "author", Instant.now());
        when(approvals.findById("approval-1")).thenReturn(Optional.of(pending));
        when(proposals.findById("proposal-1")).thenReturn(Optional.of(proposal));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(ApprovalRequest.class))).thenReturn(null);
        when(approvals.findById("approval-1")).thenReturn(Optional.of(pending));

        assertThrows(ApprovalWorkflowService.ApprovalConflictException.class,
                () -> service.decide("approval-1", rawToken, "reviewer", ApprovalDecision.APPROVE, null));
    }

    @Test void createsAuditOnlyWhenMissingAndIgnoresDuplicateAuditRace() {
        String rawToken = "raw-token";
        String patch = "patch";
        String patchHash = sha256(patch);
        ApprovalRequest pending = approval("reviewer", "reviewer@example.com", sha256(rawToken),
                patchHash, "PENDING", null);
        ApprovalRequest decided = approval("reviewer", "reviewer@example.com", sha256(rawToken),
                patchHash, "DECIDED", ApprovalDecision.APPROVE);
        PatchProposal proposal = new PatchProposal("repo", "title", patch, patchHash, "author", Instant.now());
        setId(proposal, "proposal-1");
        when(approvals.findById("approval-1")).thenReturn(Optional.of(pending));
        when(proposals.findById("proposal-1")).thenReturn(Optional.of(proposal));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(ApprovalRequest.class))).thenReturn(decided);
        when(approvals.findByProposalId("proposal-1")).thenReturn(List.of(decided));
        when(audits.existsByApprovalRequestId("approval-1")).thenReturn(false);
        when(audits.save(any(ApprovalAuditEvent.class)))
                .thenThrow(new DuplicateKeyException("already saved"));

        assertSame(decided, service.decide("approval-1", rawToken, "reviewer",
                ApprovalDecision.APPROVE, null));
        verify(audits).save(any(ApprovalAuditEvent.class));
        verify(proposals).save(argThat(value -> value.getStatus().equals("APPROVED")));
    }

    @Test void setsProposalPendingWhenApprovalSetIsEmptyOrStillPending() {
        PatchProposal proposal = new PatchProposal("repo", "title", "patch", "hash", "author", Instant.now());
        setId(proposal, "proposal-1");
        when(approvals.findByProposalId("proposal-1")).thenReturn(List.of());
        ReflectionTestUtilsSetStatus(proposal, "PENDING_APPROVAL");

        assertDecisionRefreshesProposal(proposal, List.of(), "PENDING_APPROVAL");
        ApprovalRequest undecided = approval("reviewer", "reviewer@example.com", "token", "hash",
                "PENDING", null);
        assertDecisionRefreshesProposal(proposal, List.of(undecided), "PENDING_APPROVAL");
    }

    private void assertDecisionCompletesAndRefreshesStatus(ApprovalDecision decision, String expectedStatus) {
        String rawToken = "raw-token";
        String patch = "patch";
        String patchHash = sha256(patch);
        ApprovalRequest pending = approval("reviewer", "reviewer@example.com", sha256(rawToken),
                patchHash, "PENDING", null);
        ApprovalRequest decided = approval("reviewer", "reviewer@example.com", sha256(rawToken),
                patchHash, "DECIDED", decision);
        PatchProposal proposal = new PatchProposal("repo", "title", patch, patchHash, "author", Instant.now());
        setId(proposal, "proposal-1");
        when(approvals.findById("approval-1")).thenReturn(Optional.of(pending));
        when(proposals.findById("proposal-1")).thenReturn(Optional.of(proposal));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class),
                eq(ApprovalRequest.class))).thenReturn(decided);
        when(approvals.findByProposalId("proposal-1")).thenReturn(List.of(decided));

        assertSame(decided, service.decide("approval-1", rawToken, "reviewer", decision, "reviewed"));
        verify(audits).save(any(ApprovalAuditEvent.class));
        verify(proposals).save(argThat(value -> value.getStatus().equals(expectedStatus)));
    }

    private void assertDecisionRefreshesProposal(PatchProposal proposal, List<ApprovalRequest> requests, String status) {
        when(approvals.findByProposalId("proposal-1")).thenReturn(requests);
        ReflectionTestUtilsSetStatus(proposal, "UNSET");
        when(proposals.save(proposal)).thenReturn(proposal);
        // Refresh is invoked by an idempotent decision retry.
        String rawToken = "retry-token";
        ApprovalRequest recorded = approval("reviewer", "reviewer@example.com", sha256(rawToken),
                "hash", "DECIDED", ApprovalDecision.APPROVE);
        when(approvals.findById("approval-1")).thenReturn(Optional.of(recorded));
        when(proposals.findById("proposal-1")).thenReturn(Optional.of(proposal));
        when(audits.existsByApprovalRequestId("approval-1")).thenReturn(true);
        service.decide("approval-1", rawToken, "reviewer", ApprovalDecision.APPROVE, null);
        assertEquals(status, proposal.getStatus());
    }

    private static void ReflectionTestUtilsSetStatus(PatchProposal proposal, String status) {
        proposal.setStatus(status);
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private ApprovalRequest approval(String user, String email, String tokenHash, String patchHash, String status, ApprovalDecision decision) {
        ApprovalRequest a = new ApprovalRequest("proposal-1", user, email, tokenHash, patchHash, Instant.now().plusSeconds(3600), Instant.now());
        if (decision != null) a.decide(decision, null, Instant.now());
        setId(a, "approval-1"); return a;
    }
    private static void setId(Object target, String id) {
        try { Field f=target.getClass().getDeclaredField("id"); f.setAccessible(true); f.set(target,id); }
        catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
    }
}
