package com.shah.codeagent.patch.service;

import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.approval.persistence.PatchProposalRepository;
import com.shah.codeagent.patch.config.PatchPipelineProperties;
import com.shah.codeagent.patch.domain.PatchAuditEvent;
import com.shah.codeagent.patch.domain.PatchValidationJob;
import com.shah.codeagent.patch.domain.RepositoryPullRequest;
import com.shah.codeagent.patch.git.GitHubPullRequestClient;
import com.shah.codeagent.patch.git.GitProcess;
import com.shah.codeagent.patch.persistence.PatchAuditRepository;
import com.shah.codeagent.patch.persistence.PatchValidationJobRepository;
import com.shah.codeagent.patch.sandbox.SandboxRunner;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
import org.eclipse.jgit.api.AddCommand;
import org.eclipse.jgit.api.CheckoutCommand;
import org.eclipse.jgit.api.CloneCommand;
import org.eclipse.jgit.api.CommitCommand;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.PushCommand;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.transport.RefSpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PatchPipelineServiceTest {

    private static final String PROPOSAL_ID = "proposal-123";
    private static final String REPOSITORY_ID = "repository-123";
    private static final String ACTOR = "reviewer@example.com";
    private static final String JOB_ID = "validation-job-123456";
    private static final String PATCH = "approved patch content";
    private static final String PATCH_HASH = sha256(PATCH);

    @Mock private PatchProposalRepository proposals;
    @Mock private RepositoryRegistrationRepository repositories;
    @Mock private PatchValidationJobRepository jobs;
    @Mock private PatchAuditRepository audits;
    @Mock private PatchPathValidator pathValidator;
    @Mock private SandboxRunner sandbox;
    @Mock private GitHubPullRequestClient pullRequests;
    @Mock private PatchPipelineProperties properties;
    @Mock private PatchProposal proposal;

    @TempDir Path temp;
    private PatchPipelineService service;

    @BeforeEach
    void setUp() {
        service = new PatchPipelineService(proposals, repositories, jobs, audits,
                pathValidator, sandbox, pullRequests, properties);

        when(proposals.findById(PROPOSAL_ID)).thenReturn(Optional.of(proposal));
        when(proposal.getId()).thenReturn(PROPOSAL_ID);
        when(proposal.getRepositoryId()).thenReturn(REPOSITORY_ID);
        when(proposal.getTitle()).thenReturn("Fix null handling");
        when(proposal.getPatchContent()).thenReturn(PATCH);
        when(proposal.getPatchHash()).thenReturn(PATCH_HASH);

        when(jobs.save(any(PatchValidationJob.class))).thenAnswer(invocation -> {
            PatchValidationJob job = invocation.getArgument(0);
            if (job.getId() == null) {
                ReflectionTestUtils.setField(job, "id", JOB_ID);
            }
            return job;
        });
        when(properties.getGithubToken()).thenReturn("test-token");
        when(properties.getMaxPatchBytes()).thenReturn(10_000L);
        when(properties.getGitTimeout()).thenReturn(Duration.ofSeconds(5));
        when(properties.getBranchPrefix()).thenReturn("codeagent/approved-");
        when(jobs.findFirstByProposalIdAndStatusInOrderByCreatedAtDesc(
                eq(PROPOSAL_ID), anyList())).thenReturn(Optional.empty());
    }

    @Test
    void throwsWhenProposalDoesNotExist() {
        when(proposals.findById(PROPOSAL_ID)).thenReturn(Optional.empty());

        PatchPipelineService.PipelineException error = assertThrows(
                PatchPipelineService.PipelineException.class,
                () -> service.validateAndPublish(PROPOSAL_ID, ACTOR));

        assertEquals("Proposal not found.", error.getMessage());
        verifyNoInteractions(jobs, audits, repositories, sandbox, pullRequests);
    }

    @Test
    void recordsNotApprovedPreflightFailureWithoutStartingPipeline() {
        when(proposal.getStatus()).thenReturn("PENDING_APPROVAL");

        PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

        assertFailure(result, "NOT_APPROVED");
        verifyNoInteractions(repositories, pathValidator, sandbox, pullRequests);
        verify(jobs, never()).findFirstByProposalIdAndStatusInOrderByCreatedAtDesc(
                anyString(), anyCollection());
    }

    @Test
    void recordsHashMismatchWhenApprovedHashDoesNotMatchContent() {
        when(proposal.getStatus()).thenReturn("APPROVED");
        when(proposal.getPatchHash()).thenReturn("different-hash");

        PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

        assertFailure(result, "PATCH_HASH_MISMATCH");
        verifyNoInteractions(repositories, pathValidator, sandbox, pullRequests);
    }

    @Test
    void reusesPreviouslySuccessfulJobAndDoesNotCreateAnotherPullRequest() {
        when(proposal.getStatus()).thenReturn("APPROVED");
        PatchValidationJob existing = mock(PatchValidationJob.class);
        when(jobs.findFirstByProposalIdAndStatusInOrderByCreatedAtDesc(
                eq(PROPOSAL_ID), anyList())).thenReturn(Optional.of(existing));

        PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

        assertSame(existing, result);
        verify(jobs, never()).save(any(PatchValidationJob.class));
        verifyNoInteractions(repositories, pathValidator, sandbox, pullRequests, audits);
    }

    @Test
    void recordsMissingTokenFailure() {
        when(proposal.getStatus()).thenReturn("APPROVED");
        when(properties.getGithubToken()).thenReturn("  ");

        PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

        assertFailure(result, "GITHUB_TOKEN_MISSING");
        verifyNoInteractions(repositories, pathValidator, sandbox, pullRequests);
    }

    @Test
    void rejectsPatchLargerThanLimitUsingUtf8ByteLength() {
        String nonAsciiPatch = "漢";
        when(proposal.getStatus()).thenReturn("APPROVED");
        when(proposal.getPatchContent()).thenReturn(nonAsciiPatch);
        when(proposal.getPatchHash()).thenReturn(sha256(nonAsciiPatch));
        when(properties.getMaxPatchBytes()).thenReturn(2L);

        PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

        assertFailure(result, "PATCH_TOO_LARGE");
        verifyNoInteractions(repositories, pathValidator, sandbox, pullRequests);
    }

    @Test
    void recordsUnsafePatchFailureAndDoesNotLoadRepository() {
        approveProposal();
        doThrow(new PatchPathValidator.UnsafePatchException("Unsafe path."))
                .when(pathValidator).validate(PATCH);

        PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

        assertFailure(result, "UNSAFE_PATCH");
        verifyNoInteractions(repositories, sandbox, pullRequests);
    }

    @Test
    void recordsFailureWhenRepositoryIsMissing() {
        approveProposal();
        when(pathValidator.validate(PATCH)).thenReturn(Set.of("src/App.java"));
        when(repositories.findById(REPOSITORY_ID)).thenReturn(Optional.empty());

        PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

        assertFailure(result, "VALIDATION_FAILED");
        assertTrue(result.getFailureMessage().contains("missing or inactive"));
        verifyNoInteractions(sandbox, pullRequests);
    }

    @Test
    void recordsFailureWhenRepositoryIsInactive() {
        approveProposal();
        when(pathValidator.validate(PATCH)).thenReturn(Set.of("src/App.java"));
        when(repositories.findById(REPOSITORY_ID)).thenReturn(
                Optional.of(repository(false, "main")));

        PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

        assertFailure(result, "VALIDATION_FAILED");
        assertTrue(result.getFailureMessage().contains("missing or inactive"));
        verifyNoInteractions(sandbox, pullRequests);
    }

    @Test
    void recordsFailureWhenDefaultBranchIsBlank() {
        approveProposal();
        when(pathValidator.validate(PATCH)).thenReturn(Set.of("src/App.java"));
        when(repositories.findById(REPOSITORY_ID)).thenReturn(
                Optional.of(repository(true, " ")));

        PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

        assertFailure(result, "VALIDATION_FAILED");
        assertTrue(result.getFailureMessage().contains("default branch"));
        verifyNoInteractions(sandbox, pullRequests);
    }

    @Test
    void recordsCloneFailureAsPipelineError() {
        RepositoryRegistration repo = prepareRepository();

        try (MockedStatic<Git> git = mockStatic(Git.class)) {
            git.when(Git::cloneRepository).thenThrow(new IllegalStateException("clone failed"));

            PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

            assertFailure(result, "PIPELINE_ERROR");
            verifyNoInteractions(sandbox, pullRequests);
            verify(repositories).findById(REPOSITORY_ID);
        }
    }

    @Test
    void recordsFailureWhenCloneChecksOutWrongBranch() throws Exception {
        prepareRepository();

        try (MockedStatic<Git> git = mockClone();
             MockedStatic<GitProcess> process = mockGitProcess("develop\n", "same", "same")) {
            PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

            assertFailure(result, "VALIDATION_FAILED");
            assertTrue(result.getFailureMessage().contains("configured default branch"));
            verifyNoInteractions(sandbox, pullRequests);
        }
    }

    @Test
    void recordsSandboxTimeoutAndDoesNotPublish() throws Exception {
        prepareRepository();
        when(sandbox.runTests(any(Path.class)))
                .thenReturn(new SandboxRunner.Result(false, 124, "timed out", true));

        try (MockedStatic<Git> git = mockClone();
             MockedStatic<GitProcess> process = mockGitProcess()) {
            PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

            assertFailure(result, "VALIDATION_FAILED");
            assertTrue(result.getFailureMessage().contains("exceeded timeout"));
            verify(pullRequests, never()).createPullRequestDetails(
                    anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
        }
    }

    @Test
    void recordsSandboxTestFailureAndDoesNotPublish() throws Exception {
        prepareRepository();
        when(sandbox.runTests(any(Path.class)))
                .thenReturn(new SandboxRunner.Result(false, 1, "failed", false));

        try (MockedStatic<Git> git = mockClone();
             MockedStatic<GitProcess> process = mockGitProcess()) {
            PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

            assertFailure(result, "VALIDATION_FAILED");
            assertTrue(result.getFailureMessage().contains("Exit code=1"));
            verify(pullRequests, never()).createPullRequestDetails(
                    anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
        }
    }

    @Test
    void refusesToPublishWhenTestsModifyPatchSource() throws Exception {
        prepareRepository();
        when(sandbox.runTests(any(Path.class)))
                .thenReturn(new SandboxRunner.Result(true, 0, "passed", false));

        try (MockedStatic<Git> git = mockClone();
             MockedStatic<GitProcess> process = mockGitProcess("before", "after")) {
            PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

            assertFailure(result, "VALIDATION_FAILED");
            assertTrue(result.getFailureMessage().contains("modified tracked or untracked"));
            verify(pullRequests, never()).createPullRequestDetails(
                    anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
        }
    }

    @Test
    void refusesToPublishIfProposalApprovalChangesDuringValidation() throws Exception {
        prepareRepository();
        when(sandbox.runTests(any(Path.class)))
                .thenReturn(new SandboxRunner.Result(true, 0, "passed", false));
        when(proposals.findById(PROPOSAL_ID))
                .thenReturn(Optional.of(proposal), Optional.of(proposal));
        when(proposal.getStatus()).thenReturn("APPROVED", "REJECTED");

        try (MockedStatic<Git> git = mockClone();
             MockedStatic<GitProcess> process = mockGitProcess()) {
            PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

            assertFailure(result, "VALIDATION_FAILED");
            assertTrue(result.getFailureMessage().contains("approval state changed"));
            verify(pullRequests, never()).createPullRequestDetails(
                    anyString(), anyString(), anyString(), anyString(), anyString(), anyString());
        }
    }

    @Test
    void validatesCommitsPushesAndCreatesPullRequestForApprovedPatch() throws Exception {
        prepareRepository();
        when(sandbox.runTests(any(Path.class)))
                .thenReturn(new SandboxRunner.Result(true, 0, "passed", false));
        when(pullRequests.createPullRequestDetails(anyString(), anyString(), anyString(),
                anyString(), anyString(), anyString()))
                .thenReturn(new GitHubPullRequestClient.PullRequestDetails(42,
                        "https://github.com/acme/app/pull/42"));

        CheckoutCommand checkout = mock(CheckoutCommand.class);
        AddCommand add = mock(AddCommand.class);
        CommitCommand commit = mock(CommitCommand.class);
        PushCommand push = mock(PushCommand.class);
        CloneCommand clone = mock(CloneCommand.class);
        Git gitInstance = mock(Git.class);
        Repository gitRepository = mock(Repository.class);
        Ref ref = mock(Ref.class);
        RevCommit revCommit = mock(RevCommit.class);

        when(clone.setURI(anyString())).thenReturn(clone);
        when(clone.setDirectory(any(File.class))).thenReturn(clone);
        when(clone.setBranch(anyString())).thenReturn(clone);
        when(clone.setTimeout(anyInt())).thenReturn(clone);
        when(clone.setCredentialsProvider(any())).thenReturn(clone);
        when(clone.call()).thenReturn(gitInstance);
        when(gitInstance.getRepository()).thenReturn(gitRepository);
        when(gitInstance.checkout()).thenReturn(checkout);
        when(checkout.setCreateBranch(true)).thenReturn(checkout);
        when(checkout.setName(anyString())).thenReturn(checkout);
        when(checkout.setStartPoint(anyString())).thenReturn(checkout);
        when(checkout.call()).thenReturn(ref);
        when(gitInstance.add()).thenReturn(add);
        when(add.addFilepattern(anyString())).thenReturn(add);
        when(add.call()).thenReturn(null);
        when(gitInstance.commit()).thenReturn(commit);
        when(commit.setMessage(anyString())).thenReturn(commit);
        when(commit.setAuthor(anyString(), anyString())).thenReturn(commit);
        when(commit.call()).thenReturn(revCommit);
        when(gitInstance.push()).thenReturn(push);
        when(push.setRefSpecs(any(RefSpec[].class))).thenReturn(push);
        when(push.setCredentialsProvider(any())).thenReturn(push);
        when(push.setTimeout(anyInt())).thenReturn(push);
        when(push.call()).thenReturn(List.of());

        try (MockedStatic<Git> git = mockStatic(Git.class);
             MockedStatic<GitProcess> process = mockGitProcess()) {
            git.when(Git::cloneRepository).thenReturn(clone);
            git.when(() -> Git.open(any(File.class))).thenReturn(gitInstance);

            PatchValidationJob result = service.validateAndPublish(PROPOSAL_ID, ACTOR);

            assertEquals("PULL_REQUEST_CREATED", result.getStatus());
            assertEquals("https://github.com/acme/app/pull/42", result.getPullRequestUrl());
            assertNotNull(result.getBranchName());
            assertTrue(result.getBranchName().startsWith("codeagent/approved-"));
            assertEquals(1, result.getAttempts());
            verify(sandbox).runTests(any(Path.class));
            verify(pullRequests).createPullRequestDetails(
                    eq("acme"), eq("app"), eq(result.getBranchName()), eq("main"),
                    eq("[CodeAgent] Fix null handling"), contains("Approved patch SHA-256"));
            verify(jobs, times(4)).save(any(PatchValidationJob.class));

            ArgumentCaptor<PatchAuditEvent> auditCaptor =
                    ArgumentCaptor.forClass(PatchAuditEvent.class);
            verify(audits, atLeast(2)).save(auditCaptor.capture());
            assertTrue(auditCaptor.getAllValues().stream()
                    .anyMatch(event -> event.getEvent().equals("PULL_REQUEST_CREATED")));
        }
    }

    @Test
    void validatesTwoApprovedIssuePatchesIndependentlyBeforePipelineWork() {
        String firstPatch = "diff --git a/src/First.java b/src/First.java\n"
                + "index 1111111..2222222 100644\n--- a/src/First.java\n+++ b/src/First.java\n"
                + "@@ -1 +1 @@\n-old first\n+new first\n";
        String secondPatch = "diff --git a/src/Second.java b/src/Second.java\n"
                + "index 3333333..4444444 100644\n--- a/src/Second.java\n+++ b/src/Second.java\n"
                + "@@ -1 +1 @@\n-old second\n+new second\n";
        PatchProposal first = approvedProposal("proposal-1", firstPatch);
        PatchProposal second = approvedProposal("proposal-2", secondPatch);
        when(proposals.findById("proposal-1")).thenReturn(Optional.of(first));
        when(proposals.findById("proposal-2")).thenReturn(Optional.of(second));
        PatchPipelineService validatingService = new PatchPipelineService(proposals, repositories, jobs, audits,
                new PatchPathValidator(), sandbox, pullRequests, properties);
        RepositoryPullRequest pullRequest = new RepositoryPullRequest(REPOSITORY_ID,
                List.of("issue-1", "issue-2"), List.of("proposal-1", "proposal-2"),
                "repo:batch-key", ACTOR, Instant.now());

        PatchValidationJob result = validatingService.validateAndPublishBatch(
                pullRequest, List.of(first, second), ACTOR);

        assertFailure(result, "VALIDATION_FAILED");
        assertTrue(result.getFailureMessage().contains("Repository is missing or inactive."));
    }

    @Test
    void appliesTwoApprovedIssuePatchFilesSequentially() throws Exception {
        Files.writeString(temp.resolve("First.java"), "old first\n");
        Files.writeString(temp.resolve("Second.java"), "old second\n");
        try (Git git = Git.init().setDirectory(temp.toFile()).call()) {
            git.add().addFilepattern(".").call();
            git.commit().setMessage("baseline").setAuthor("test", "test@example.com").call();
        }
        String firstPatch = "diff --git a/First.java b/First.java\n"
                + "--- a/First.java\n+++ b/First.java\n@@ -1 +1 @@\n-old first\n+new first\n";
        String secondPatch = "diff --git a/Second.java b/Second.java\n"
                + "--- a/Second.java\n+++ b/Second.java\n@@ -1 +1 @@\n-old second\n+new second\n";

        service.applyPatch(temp, firstPatch, 0);
        service.applyPatch(temp, secondPatch, 1);

        assertEquals("new first\n", Files.readString(temp.resolve("First.java")));
        assertEquals("new second\n", Files.readString(temp.resolve("Second.java")));
    }

    @Test
    void returnsJobOnlyToRequestingActor() {
        PatchValidationJob job = mock(PatchValidationJob.class);
        when(jobs.findById(JOB_ID)).thenReturn(Optional.of(job));
        when(job.getRequestedBy()).thenReturn(ACTOR);

        assertSame(job, service.getJob(JOB_ID, ACTOR));
    }

    @Test
    void deniesJobAccessToDifferentActor() {
        PatchValidationJob job = mock(PatchValidationJob.class);
        when(jobs.findById(JOB_ID)).thenReturn(Optional.of(job));
        when(job.getRequestedBy()).thenReturn("other@example.com");

        assertThrows(AccessDeniedException.class, () -> service.getJob(JOB_ID, ACTOR));
    }

    @Test
    void throwsWhenValidationJobDoesNotExist() {
        when(jobs.findById("missing-job")).thenReturn(Optional.empty());

        PatchPipelineService.PipelineException error = assertThrows(
                PatchPipelineService.PipelineException.class,
                () -> service.getJob("missing-job", ACTOR));

        assertEquals("Validation job not found.", error.getMessage());
    }

    @Test
    void preflightFailureAuditContainsActorProposalAndHash() {
        when(proposal.getStatus()).thenReturn("REJECTED");

        service.validateAndPublish(PROPOSAL_ID, ACTOR);

        ArgumentCaptor<PatchAuditEvent> captor = ArgumentCaptor.forClass(PatchAuditEvent.class);
        verify(audits).save(captor.capture());
        PatchAuditEvent event = captor.getValue();
        assertEquals(PROPOSAL_ID, event.getProposalId());
        assertEquals(ACTOR, event.getActor());
        assertEquals("NOT_APPROVED", event.getEvent());
        assertEquals(PATCH_HASH, event.getPatchHash());
        assertTrue(event.getDetail().contains("actualSha256=" + PATCH_HASH));
    }

    @Test
    void truncatesAuditDetailsToFiveHundredCharacters() {
        approveProposal();
        doThrow(new IllegalArgumentException("x".repeat(600)))
                .when(pathValidator).validate(PATCH);

        service.validateAndPublish(PROPOSAL_ID, ACTOR);

        ArgumentCaptor<PatchAuditEvent> captor = ArgumentCaptor.forClass(PatchAuditEvent.class);
        verify(audits, atLeastOnce()).save(captor.capture());
        assertTrue(captor.getAllValues().stream()
                .allMatch(event -> event.getDetail().length() <= 500));
    }

    private void approveProposal() {
        when(proposal.getStatus()).thenReturn("APPROVED");
    }

    private static PatchProposal approvedProposal(String id, String patch) {
        PatchProposal result = new PatchProposal(REPOSITORY_ID, id.replace("proposal", "issue"),
                "revision-1", id, patch, sha256(patch), ACTOR, Instant.now());
        ReflectionTestUtils.setField(result, "id", id);
        result.setStatus("APPROVED");
        return result;
    }

    private RepositoryRegistration prepareRepository() {
        approveProposal();
        when(pathValidator.validate(PATCH)).thenReturn(Set.of("src/App.java"));
        RepositoryRegistration repo = repository(true, "main");
        when(repositories.findById(REPOSITORY_ID)).thenReturn(Optional.of(repo));
        return repo;
    }

    private static RepositoryRegistration repository(boolean active, String branch) {
        return new RepositoryRegistration("https://github.com/acme/app", "acme", "app",
                branch, active, null, Instant.now());
    }

    private void assertFailure(PatchValidationJob job, String code) {
        assertNotNull(job);
        assertEquals("FAILED", job.getStatus());
        assertEquals(code, job.getFailureCode());
        assertNotNull(job.getFailureMessage());
        assertNotNull(job.getFinishedAt());
    }

    private MockedStatic<Git> mockClone() throws Exception {
        CloneCommand clone = mock(CloneCommand.class);
        Git gitInstance = mock(Git.class);
        CheckoutCommand checkout = mock(CheckoutCommand.class);
        when(clone.setURI(anyString())).thenReturn(clone);
        when(clone.setDirectory(any(File.class))).thenReturn(clone);
        when(clone.setBranch(anyString())).thenReturn(clone);
        when(clone.setTimeout(anyInt())).thenReturn(clone);
        when(clone.setCredentialsProvider(any())).thenReturn(clone);
        when(clone.call()).thenReturn(gitInstance);
        when(gitInstance.checkout()).thenReturn(checkout);
        when(checkout.setCreateBranch(true)).thenReturn(checkout);
        when(checkout.setName(anyString())).thenReturn(checkout);
        when(checkout.setStartPoint(anyString())).thenReturn(checkout);
        when(checkout.call()).thenReturn(mock(Ref.class));

        MockedStatic<Git> git = mockStatic(Git.class);
        git.when(Git::cloneRepository).thenReturn(clone);
        git.when(() -> Git.open(any(File.class))).thenReturn(gitInstance);
        return git;
    }

    private MockedStatic<GitProcess> mockGitProcess() {
        return mockGitProcess("main\n", "same", "same");
    }

    private MockedStatic<GitProcess> mockGitProcess(String beforeDiff, String afterDiff) {
        return mockGitProcess("main\n", beforeDiff, afterDiff);
    }

    private MockedStatic<GitProcess> mockGitProcess(
            String checkedOutBranch, String beforeDiff, String afterDiff) {
        MockedStatic<GitProcess> process = mockStatic(GitProcess.class);
        process.when(() -> GitProcess.run(any(Path.class), any(Duration.class),
                eq("branch"), eq("--show-current"))).thenReturn(checkedOutBranch);
        process.when(() -> GitProcess.run(any(Path.class), any(Duration.class),
                eq("diff"), eq("--binary"), eq("HEAD")))
                .thenReturn(beforeDiff, afterDiff);
        return process;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
