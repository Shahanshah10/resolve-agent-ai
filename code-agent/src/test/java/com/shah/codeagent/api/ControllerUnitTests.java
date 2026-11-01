package com.shah.codeagent.api;

import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.patch.api.PatchProposalController;
import com.shah.codeagent.approval.service.ApprovalWorkflowService;
import com.shah.codeagent.common.api.ApiInfoController;
import com.shah.codeagent.issue.api.DiscoveryReportController;
import com.shah.codeagent.issue.api.DiscoveryReportRequest;
import com.shah.codeagent.issue.api.IssueController;
import com.shah.codeagent.issue.domain.CodeIssue;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.issue.service.IssueDiscoveryService;
import com.shah.codeagent.patch.api.PatchValidationController;
import com.shah.codeagent.patch.api.PatchValidationJobController;
import com.shah.codeagent.patch.domain.PatchValidationJob;
import com.shah.codeagent.patch.service.PatchPipelineService;
import com.shah.codeagent.repository.api.RegisterRepositoryRequest;
import com.shah.codeagent.repository.api.RepositoryController;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
import com.shah.codeagent.repository.service.RepositoryRegistrationService;
import com.shah.codeagent.scan.ScanJob;
import com.shah.codeagent.scan.ScanJobController;
import com.shah.codeagent.scan.ScanJobRepository;
import com.shah.codeagent.scan.ScanJobService;
import com.shah.codeagent.webhook.api.GitHubWebhookController;
import com.shah.codeagent.webhook.service.GitHubWebhookService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ControllerUnitTests {
    @Test
    void apiInfoContainsExpectedStateAndTimestamp() {
        Map<String, Object> info = new ApiInfoController().info();
        assertEquals("CodeAgent AI", info.get("application"));
        assertEquals("FOUNDATION_READY", info.get("status"));
        assertNotNull(Instant.parse((String) info.get("timestamp")));
        assertTrue(((String) info.get("message")).contains("Phase 1"));
    }

    @Test
    void issueControllerUsesSafePaginationAndRepositoryFilter() {
        CodeIssueRepository repository = mock(CodeIssueRepository.class);
        Page<CodeIssue> empty = new PageImpl<>(List.of());
        when(repository.findByStatusNotOrStatusIsNull(eq("MERGED"), any(Pageable.class))).thenReturn(empty);
        when(repository.findByRepositoryIdAndStatusNot(eq("repo"), eq("MERGED"), any(Pageable.class))).thenReturn(empty);
        IssueController controller = new IssueController(repository, mock(com.shah.codeagent.issue.service.IssuePatchProposalService.class));

        Pageable tooLargePage = mock(Pageable.class);
        when(tooLargePage.getPageNumber()).thenReturn(-1);
        when(tooLargePage.getPageSize()).thenReturn(200);
        assertSame(empty, controller.list(null, tooLargePage));
        verify(repository).findByStatusNotOrStatusIsNull(eq("MERGED"), argThat((Pageable page) -> page.getPageNumber() == 0 && page.getPageSize() == 100
                && page.getSort().getOrderFor("lastDiscoveredAt").isDescending()));
        Pageable zeroSizePage = mock(Pageable.class);
        when(zeroSizePage.getPageNumber()).thenReturn(2);
        when(zeroSizePage.getPageSize()).thenReturn(0);
        assertSame(empty, controller.list("repo", zeroSizePage));
        verify(repository).findByRepositoryIdAndStatusNot(eq("repo"), eq("MERGED"), argThat((Pageable page) ->
                page.getPageNumber() == 2 && page.getPageSize() == 1));
        Pageable ordinaryPage = mock(Pageable.class);
        when(ordinaryPage.getPageNumber()).thenReturn(0);
        when(ordinaryPage.getPageSize()).thenReturn(20);
        controller.list(" ", ordinaryPage);
        verify(repository, times(2)).findByStatusNotOrStatusIsNull(eq("MERGED"), any(Pageable.class));
    }

    @Test
    void discoveryReportRejectsMissingAndInactiveRepositoriesAndPersistsActiveReports() {
        RepositoryRegistrationRepository repositories = mock(RepositoryRegistrationRepository.class);
        IssueDiscoveryService discovery = mock(IssueDiscoveryService.class);
        DiscoveryReportController controller = new DiscoveryReportController(repositories, discovery);
        DiscoveryReportRequest request = new DiscoveryReportRequest("scanner", "revision",
                List.of(new DiscoveryReportRequest.FindingInput("rule", "title", "description",
                        "src/A.java", "high", "high", "evidence", "fingerprint")));
        when(repositories.findById("missing")).thenReturn(Optional.empty());
        assertThrows(RepositoryRegistrationService.RepositoryNotFoundException.class,
                () -> controller.submit("missing", request));
        when(repositories.findById("inactive")).thenReturn(Optional.of(repository("inactive", false)));
        assertThrows(IllegalStateException.class, () -> controller.submit("inactive", request));
        when(repositories.findById("active")).thenReturn(Optional.of(repository("active", true)));
        when(discovery.persistFindings(eq("active"), eq("revision"), anyList())).thenReturn(1);

        var accepted = controller.submit("active", request);

        assertEquals("active", accepted.repositoryId());
        assertEquals("revision", accepted.revision());
        assertEquals("scanner", accepted.source());
        assertEquals(1, accepted.submittedFindings());
        assertEquals(1, accepted.processedFindings());
        verify(discovery).persistFindings(eq("active"), eq("revision"), argThat(findings ->
                findings.size() == 1 && findings.getFirst().source().equals("scanner")));
    }

    @Test
    void repositoryControllerDelegatesAllOperationsAndSetsResponseStatuses() {
        RepositoryRegistrationService registrations = mock(RepositoryRegistrationService.class);
        ScanJobService scans = mock(ScanJobService.class);
        RepositoryController controller = new RepositoryController(registrations, scans);
        RegisterRepositoryRequest request = new RegisterRepositoryRequest("https://github.com/acme/app", null, true);
        RepositoryRegistration registration = repository("repo", true);
        when(registrations.register(request)).thenReturn(registration);
        when(registrations.list()).thenReturn(List.of(registration));
        when(registrations.get("repo")).thenReturn(registration);

        var created = controller.register(request);
        assertEquals(201, created.getStatusCode().value());
        assertSame(registration, created.getBody());
        assertEquals(List.of(registration), controller.list());
        assertSame(registration, controller.get("repo"));
        var deleted = controller.deactivate("repo");
        assertEquals(204, deleted.getStatusCode().value());
        assertNull(deleted.getBody());

        ScanJob job = new ScanJob("repo", "key", "MANUAL", null, Instant.now());
        when(scans.enqueue("repo", "idempotency", "MANUAL", null)).thenReturn(job);
        var accepted = controller.scan("repo", "idempotency");
        assertEquals(202, accepted.getStatusCode().value());
        assertSame(job, accepted.getBody());
        verify(registrations).delete("repo");
    }

    @Test
    void patchProposalControllerMapsCreatedProposal() {
        ApprovalWorkflowService service = mock(ApprovalWorkflowService.class);
        PatchProposalController controller = new PatchProposalController(service,
                mock(com.shah.codeagent.approval.persistence.PatchProposalRepository.class));
        PatchProposal proposal = mock(PatchProposal.class);
        when(proposal.getId()).thenReturn("proposal");
        when(proposal.getRepositoryId()).thenReturn("repo");
        when(proposal.getTitle()).thenReturn("fix");
        when(proposal.getPatchHash()).thenReturn("hash");
        when(proposal.getStatus()).thenReturn("PENDING_APPROVAL");
        when(proposal.getCreatedAt()).thenReturn(Instant.now());
        when(service.createProposal("repo", "fix", "diff", "developer")).thenReturn(proposal);
        var response = controller.create(new com.shah.codeagent.approval.api.CreatePatchProposalRequest(
                "repo", "fix", "diff"), auth("developer"));
        assertEquals("proposal", response.proposalId());
        assertEquals("repo", response.repositoryId());
        assertEquals("fix", response.title());
        assertEquals("hash", response.patchHash());
        assertEquals("PENDING_APPROVAL", response.status());
        assertNotNull(response.createdAt());
    }

    @Test
    void patchValidationAndJobControllersMapPipelineJobsAndActor() {
        PatchPipelineService service = mock(PatchPipelineService.class);
        com.shah.codeagent.approval.persistence.PatchProposalRepository proposals =
                mock(com.shah.codeagent.approval.persistence.PatchProposalRepository.class);
        com.shah.codeagent.patch.persistence.PatchValidationJobRepository validationJobs =
                mock(com.shah.codeagent.patch.persistence.PatchValidationJobRepository.class);
        PatchProposal proposal = mock(PatchProposal.class);
        when(proposal.getIssueId()).thenReturn(null);
        when(proposals.findById("proposal")).thenReturn(Optional.of(proposal));
        PatchValidationController validation = new PatchValidationController(service,
                mock(com.shah.codeagent.patch.service.RepositoryPullRequestService.class), proposals, validationJobs);
        PatchValidationJobController jobs = new PatchValidationJobController(service);
        PatchValidationJob job = new PatchValidationJob("proposal", "hash", "actor", Instant.now());
        when(service.validateAndPublish("proposal", "actor")).thenReturn(job);
        when(service.getJob("job", "actor")).thenReturn(job);

        var created = validation.validateAndPublish("proposal", auth("actor"));
        var fetched = jobs.get("job", auth("actor"));
        assertEquals("proposal", created.proposalId());
        assertEquals("hash", created.approvedPatchHash());
        assertEquals("actor", created.requestedBy());
        assertEquals("proposal", fetched.proposalId());
        verify(service).validateAndPublish("proposal", "actor");
        verify(service).getJob("job", "actor");
    }

    @Test
    void scanJobControllerReturnsJobAndRaisesNotFoundForMissingJob() {
        ScanJobRepository jobs = mock(ScanJobRepository.class);
        ScanJob job = new ScanJob("repo", "key", "manual", null, Instant.now());
        when(jobs.findById("job")).thenReturn(Optional.of(job));
        when(jobs.findById("missing")).thenReturn(Optional.empty());
        ScanJobController controller = new ScanJobController(jobs);
        assertSame(job, controller.get("job"));
        assertThrows(ScanJobController.ScanNotFoundException.class, () -> controller.get("missing"));
    }

    @Test
    void webhookControllerReturnsAcceptedAndMapsRequestErrors() throws Exception {
        GitHubWebhookService service = mock(GitHubWebhookService.class);
        com.shah.codeagent.webhook.service.GitHubWebhookSignatureVerifier verifier =
                mock(com.shah.codeagent.webhook.service.GitHubWebhookSignatureVerifier.class);
        GitHubWebhookController controller = new GitHubWebhookController(verifier, service);
        byte[] body = "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(verifier.isValid(body, "sha256=ok")).thenReturn(true);
        when(service.accept("delivery", "push", body))
                .thenReturn(new GitHubWebhookService.Result(false, "scan_queued", "repo", "job"));
        var response = controller.receive(body, "sha256=ok", "delivery", "push");
        assertEquals(202, response.getStatusCode().value());
        assertEquals("scan_queued", ((GitHubWebhookService.Result) response.getBody()).outcome());

        when(verifier.isValid(body, "sha256=bad")).thenReturn(false);
        assertEquals(401, controller.receive(body, "sha256=bad", "delivery", "push").getStatusCode().value());
        verify(service, only()).accept("delivery", "push", body);
    }

    private static RepositoryRegistration repository(String id, boolean active) {
        RepositoryRegistration repository = new RepositoryRegistration(
                "https://github.com/acme/app", "acme", "app", "main", active, null, Instant.now());
        repository.setId(id);
        return repository;
    }

    private static UsernamePasswordAuthenticationToken auth(String username) {
        return UsernamePasswordAuthenticationToken.authenticated(username, "test", List.of());
    }
}
