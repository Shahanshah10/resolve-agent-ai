package com.shah.codeagent.issue;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.approval.service.ApprovalWorkflowService;
import com.shah.codeagent.issue.domain.CodeIssue;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.issue.service.IssuePatchProposalService;
import com.shah.codeagent.patch.service.PatchPathValidator;
import com.shah.codeagent.issue.ai.UnifiedDiffGenerator;
import com.shah.codeagent.repository.RepositoryCheckout;
import com.shah.codeagent.repository.RepositoryCheckoutService;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;

class IssuePatchProposalServiceTests {
    @TempDir
    Path temp;

    @Test
    void validatesGeneratedPatchAndCreatesLinkedApprovalProposal() throws Exception {
        CodeIssueRepository issues = mock(CodeIssueRepository.class);
        RepositoryRegistrationRepository repositories = mock(RepositoryRegistrationRepository.class);
        RepositoryCheckoutService checkouts = mock(RepositoryCheckoutService.class);
        PatchProposalGenerator generator = mock(PatchProposalGenerator.class);
        UnifiedDiffGenerator diffGenerator = mock(UnifiedDiffGenerator.class);
        ApprovalWorkflowService approvals = mock(ApprovalWorkflowService.class);
        CodeIssue issue = mock(CodeIssue.class);
        RepositoryRegistration repository = mock(RepositoryRegistration.class);
        RepositoryCheckout checkout = mock(RepositoryCheckout.class);
        PatchProposal proposal = mock(PatchProposal.class);
        String patch = "diff --git a/src/App.java b/src/App.java\n--- a/src/App.java\n+++ b/src/App.java\n";
        Files.createDirectories(temp.resolve("src"));
        Files.writeString(temp.resolve("src/App.java"), "class App {}\n");
        when(issue.getId()).thenReturn("issue-1");
        when(issue.getRepositoryId()).thenReturn("repo-1");
        when(issue.getSourceRevision()).thenReturn("abc123");
        when(issue.getReviewDecision()).thenReturn("INCLUDE");
        when(issue.getFilePath()).thenReturn("src/App.java");
        when(issue.getTitle()).thenReturn("Fix App");
        when(issue.getReviewComment()).thenReturn("Reviewed for safety.");
        when(issues.findById("issue-1")).thenReturn(Optional.of(issue));
        when(repositories.findById("repo-1")).thenReturn(Optional.of(repository));
        when(repository.isActive()).thenReturn(true);
        when(checkouts.checkout(repository, "abc123")).thenReturn(checkout);
        when(checkout.directory()).thenReturn(temp);
        when(issue.getDescription()).thenReturn("Fix App issue");
        when(generator.generate("src/App.java", "class App {}\n", "Fix App issue"))
                .thenReturn(new PatchProposalGenerator.GeneratedSource("class App { int fixed; }\n", "Added a safe field."));
        when(diffGenerator.generate("src/App.java", "class App {}\n", "class App { int fixed; }\n"))
                .thenReturn(patch);
        when(approvals.createProposal("repo-1", "issue-1", "abc123", "Fix App", patch,
                "reviewer", "Added a safe field.", "Reviewed for safety."))
                .thenReturn(proposal);

        IssuePatchProposalService service = new IssuePatchProposalService(issues, repositories, checkouts,
                generator, new PatchPathValidator(), approvals, diffGenerator);

        assertSame(proposal, service.propose("issue-1", "reviewer"));
        verify(approvals).createProposal("repo-1", "issue-1", "abc123", "Fix App", patch,
                "reviewer", "Added a safe field.", "Reviewed for safety.");
    }

    @Test
    void rejectsMissingIssueBeforeAnyProposalWork() {
        CodeIssueRepository issues = mock(CodeIssueRepository.class);
        RepositoryRegistrationRepository repositories = mock(RepositoryRegistrationRepository.class);
        RepositoryCheckoutService checkouts = mock(RepositoryCheckoutService.class);
        PatchProposalGenerator generator = mock(PatchProposalGenerator.class);
        UnifiedDiffGenerator diffGenerator = mock(UnifiedDiffGenerator.class);
        ApprovalWorkflowService approvals = mock(ApprovalWorkflowService.class);
        when(issues.findById("missing")).thenReturn(Optional.empty());

        IssuePatchProposalService service = new IssuePatchProposalService(issues, repositories, checkouts,
                generator, new PatchPathValidator(), approvals, diffGenerator);

        assertThrows(IllegalArgumentException.class, () -> service.propose("missing", "reviewer"));
        verifyNoInteractions(repositories, checkouts, generator, approvals);
    }
}
