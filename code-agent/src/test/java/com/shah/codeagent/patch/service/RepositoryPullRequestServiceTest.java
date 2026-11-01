package com.shah.codeagent.patch.service;

import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.approval.persistence.PatchProposalRepository;
import com.shah.codeagent.issue.domain.CodeIssue;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.issue.service.IssueWorkflowService;
import com.shah.codeagent.patch.domain.PatchValidationJob;
import com.shah.codeagent.patch.domain.RepositoryPullRequest;
import com.shah.codeagent.patch.persistence.PatchValidationJobRepository;
import com.shah.codeagent.patch.persistence.RepositoryPullRequestRepository;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RepositoryPullRequestServiceTest {
    @Test
    void createsOnePullRequestForIncludedApprovedIssueAndReplaysIdempotently() {
        var repositories = mock(RepositoryRegistrationRepository.class);
        var issues = mock(CodeIssueRepository.class);
        var proposals = mock(PatchProposalRepository.class);
        var pullRequests = mock(RepositoryPullRequestRepository.class);
        var jobs = mock(PatchValidationJobRepository.class);
        var workflow = mock(IssueWorkflowService.class);
        var pipeline = mock(PatchPipelineService.class);
        RepositoryRegistration registration = mock(RepositoryRegistration.class);
        CodeIssue issue = mock(CodeIssue.class);
        PatchProposal proposal = mock(PatchProposal.class);
        when(repositories.findById("repo-1")).thenReturn(Optional.of(registration));
        when(registration.isActive()).thenReturn(true);
        when(registration.getOwner()).thenReturn("acme");
        when(registration.getName()).thenReturn("app");
        when(pullRequests.findByIdempotencyKey("repo-1:request-1")).thenReturn(Optional.empty());
        when(proposals.findById("proposal-1")).thenReturn(Optional.of(proposal));
        when(proposal.getId()).thenReturn("proposal-1");
        when(proposal.getRepositoryId()).thenReturn("repo-1");
        when(proposal.getIssueId()).thenReturn("issue-1");
        when(proposal.getSourceRevision()).thenReturn("revision");
        when(proposal.getStatus()).thenReturn("APPROVED");
        when(issues.findById("issue-1")).thenReturn(Optional.of(issue));
        when(issue.getId()).thenReturn("issue-1");
        when(issue.getRepositoryId()).thenReturn("repo-1");
        when(issue.getSourceRevision()).thenReturn("revision");
        when(issue.getReviewDecision()).thenReturn("INCLUDE");
        when(issue.getStatus()).thenReturn("OPEN");
        when(issue.isLocked()).thenReturn(false);
        when(pullRequests.save(any(RepositoryPullRequest.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(pipeline.validateAndPublishBatch(any(), anyList(), eq("developer"))).thenAnswer(invocation -> {
            RepositoryPullRequest managed = invocation.getArgument(0);
            PatchValidationJob job = new PatchValidationJob(managed.getId(), "combined-hash", "developer", Instant.now());
            job.passed("feature", 42, "https://github.com/acme/app/pull/42", Instant.now());
            job.recordTestResult(true, 0, false);
            return job;
        });
        RepositoryPullRequestService service = new RepositoryPullRequestService(
                repositories, issues, proposals, pullRequests, jobs, workflow, pipeline);

        RepositoryPullRequest created = service.create("repo-1", "request-1", List.of("proposal-1"), "developer");

        assertEquals("OPEN", created.getStatus());
        assertEquals(42, created.getNumber());
        assertEquals("PASSED", created.getTestStatus());
        assertEquals(List.of("issue-1"), created.getIssueIds());
        verify(workflow).lockIssues(created);
        verify(workflow).markPullRequestStatus(created, "OPEN", null, null);

        when(pullRequests.findByIdempotencyKey("repo-1:request-1")).thenReturn(Optional.of(created));
        RepositoryPullRequest replay = service.create("repo-1", "request-1", List.of("proposal-1"), "developer");
        assertSame(created, replay);
        verify(pipeline, times(1)).validateAndPublishBatch(any(), anyList(), anyString());
    }

    @Test
    void lockedOrNotIncludedIssueCannotEnterPullRequestExecution() {
        var repositories = mock(RepositoryRegistrationRepository.class);
        var issues = mock(CodeIssueRepository.class);
        var proposals = mock(PatchProposalRepository.class);
        var pullRequests = mock(RepositoryPullRequestRepository.class);
        var jobs = mock(PatchValidationJobRepository.class);
        var workflow = mock(IssueWorkflowService.class);
        var pipeline = mock(PatchPipelineService.class);
        RepositoryRegistration registration = mock(RepositoryRegistration.class);
        CodeIssue issue = mock(CodeIssue.class);
        PatchProposal proposal = mock(PatchProposal.class);
        when(repositories.findById("repo-1")).thenReturn(Optional.of(registration));
        when(registration.isActive()).thenReturn(true);
        when(registration.getOwner()).thenReturn("acme");
        when(registration.getName()).thenReturn("app");
        when(pullRequests.findByIdempotencyKey("repo-1:request-1")).thenReturn(Optional.empty());
        when(proposals.findById("proposal-1")).thenReturn(Optional.of(proposal));
        when(proposal.getRepositoryId()).thenReturn("repo-1");
        when(proposal.getIssueId()).thenReturn("issue-1");
        when(proposal.getSourceRevision()).thenReturn("revision");
        when(proposal.getStatus()).thenReturn("APPROVED");
        when(issues.findById("issue-1")).thenReturn(Optional.of(issue));
        when(issue.getRepositoryId()).thenReturn("repo-1");
        when(issue.getSourceRevision()).thenReturn("revision");
        when(issue.getReviewDecision()).thenReturn("INCLUDE");
        when(issue.getStatus()).thenReturn("OPEN");
        when(issue.isLocked()).thenReturn(true);

        RepositoryPullRequestService service = new RepositoryPullRequestService(
                repositories, issues, proposals, pullRequests, jobs, workflow, pipeline);
        assertThrows(IllegalStateException.class,
                () -> service.create("repo-1", "request-1", List.of("proposal-1"), "developer"));
        verifyNoInteractions(pipeline, workflow);
    }
}
