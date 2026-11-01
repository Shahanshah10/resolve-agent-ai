package com.shah.codeagent.issue.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.approval.service.ApprovalWorkflowService;
import com.shah.codeagent.issue.PatchProposalGenerator;
import com.shah.codeagent.issue.ai.UnifiedDiffGenerator;
import com.shah.codeagent.issue.domain.CodeIssue;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.patch.service.PatchPathValidator;
import com.shah.codeagent.repository.RepositoryCheckout;
import com.shah.codeagent.repository.RepositoryCheckoutService;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;

import org.eclipse.jgit.api.errors.GitAPIException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

@Service
public class IssuePatchProposalService {

    private static final Logger log = LoggerFactory.getLogger(IssuePatchProposalService.class);
    private static final long MAX_SOURCE_SIZE = 200_000L;

    private final CodeIssueRepository issues;
    private final RepositoryRegistrationRepository repositories;
    private final RepositoryCheckoutService checkouts;
    private final PatchPathValidator patchValidator;
    private final ApprovalWorkflowService approvals;
    private final PatchProposalGenerator patchProposalGenerator;
    private final UnifiedDiffGenerator unifiedDiffGenerator;

    public IssuePatchProposalService(CodeIssueRepository issues, RepositoryRegistrationRepository repositories, RepositoryCheckoutService checkouts, PatchProposalGenerator patchProposalGenerator, PatchPathValidator patchValidator, ApprovalWorkflowService approvals, UnifiedDiffGenerator unifiedDiffGenerator) {

        this.issues = issues;
        this.repositories = repositories;
        this.checkouts = checkouts;
        this.patchProposalGenerator = patchProposalGenerator;
        this.patchValidator = patchValidator;
        this.approvals = approvals;
        this.unifiedDiffGenerator = unifiedDiffGenerator;
    }

    public PatchProposal propose(String issueId, String actor) throws IOException, GitAPIException {
        return propose(issueId, actor, null);
    }

    public ApprovalWorkflowService.ProposalNotificationBatch newProposalNotificationBatch() {
        return approvals.newProposalNotificationBatch();
    }

    public void sendProposalNotifications(ApprovalWorkflowService.ProposalNotificationBatch notificationBatch) {
        approvals.sendProposalNotifications(notificationBatch);
    }

    public PatchProposal propose(String issueId, String actor,
                                 ApprovalWorkflowService.ProposalNotificationBatch notificationBatch)
            throws IOException, GitAPIException {

        var issue = issues.findById(requireText(issueId)).orElseThrow(() -> new IllegalArgumentException("Issue not found."));
        if ("MERGED".equals(issue.getStatus()) || issue.isLocked()) {
            log.warn("workflow_event action=patch_generation outcome=rejected issueId={} reason=inactive_or_locked correlationId={}",
                    issue.getId(), MDC.get("correlationId"));
            throw new IllegalStateException("Issue is locked or no longer active.");
        }
        if (!"INCLUDE".equals(issue.getReviewDecision())) {
            log.warn("workflow_event action=patch_generation outcome=rejected issueId={} reason=not_included correlationId={}",
                    issue.getId(), MDC.get("correlationId"));
            throw new IllegalStateException("Issue must be explicitly included by review before patch generation.");
        }
        log.info("workflow_event action=patch_generation outcome=started issueId={} repositoryId={} correlationId={}",
                issue.getId(), issue.getRepositoryId(), MDC.get("correlationId"));
        try {
            PatchProposal proposal = generateProposal(issue, actor, notificationBatch);
            log.info("workflow_event action=patch_generation outcome=generated issueId={} proposalId={} correlationId={}",
                    issue.getId(), proposal.getId(), MDC.get("correlationId"));
            return proposal;
        } catch (IOException | GitAPIException | RuntimeException exception) {
            log.warn("workflow_event action=patch_generation outcome=failed issueId={} failureType={} correlationId={}",
                    issue.getId(), exception.getClass().getSimpleName(), MDC.get("correlationId"));
            throw exception;
        }
    }

    private PatchProposal generateProposal(CodeIssue issue, String actor,
                                           ApprovalWorkflowService.ProposalNotificationBatch notificationBatch)
            throws IOException, GitAPIException {
        var repository = repositories.findById(issue.getRepositoryId()).filter(RepositoryRegistration::isActive).orElseThrow(() -> new IllegalArgumentException("Repository is missing or inactive."));

        String patch;
        String explanation;

        try (RepositoryCheckout checkout = checkouts.checkout(repository, issue.getSourceRevision())) {

            Path root = checkout.directory().toAbsolutePath().normalize();

            Path source = validateSourcePath(root, issue.getFilePath());

            if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(source)) {
                throw new IllegalArgumentException("Issue source file is missing or is not a regular file.");
            }

            long sourceSize = Files.size(source);

            if (sourceSize > MAX_SOURCE_SIZE) {
                throw new IllegalArgumentException("Issue source file exceeds proposal limit.");
            }

            // Read the actual source from the checked-out repository.
            String originalSource = Files.readString(source);

            if (originalSource.isBlank()) {
                throw new IllegalArgumentException("Issue source file is empty.");
            }

            // Ask Qwen to return the complete updated source code.
            PatchProposalGenerator.GeneratedSource generated = patchProposalGenerator.generate(
                    issue.getFilePath(), originalSource, issue.getDescription());
            if (generated == null)
                throw new IllegalStateException("AI did not return a patch generation result.");
            explanation = generated.explanation();
            String updatedSource = generated.updatedSource();

            if (updatedSource == null || updatedSource.isBlank()) {
                throw new IllegalStateException("AI generated empty source code.");
            }

            // Convert complete source code into a valid unified Git diff.
            patch = unifiedDiffGenerator.generate(issue.getFilePath(), originalSource, updatedSource);
        }

        // Validate the generated Git diff before creating the proposal.
        patchValidator.validate(patch);

        if (notificationBatch == null) {
            return approvals.createProposal(issue.getRepositoryId(), issue.getId(), issue.getSourceRevision(),
                    issue.getTitle(), patch, actor, explanation, issue.getReviewComment());
        }
        return approvals.createProposal(issue.getRepositoryId(), issue.getId(), issue.getSourceRevision(),
                issue.getTitle(), patch, actor, explanation, issue.getReviewComment(), notificationBatch);
    }

    private static String requireText(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Issue ID is required.");
        }

        return value.trim();
    }

    private static Path validateSourcePath(Path root, String filePath) {

        if (filePath == null || filePath.isBlank() || filePath.startsWith("/") || filePath.contains("\\") || filePath.contains("\0")) {
            throw new IllegalArgumentException("Issue file path must be repository-relative.");
        }

        Path relativePath = Path.of(filePath);

        if (relativePath.isAbsolute() || java.util.Arrays.stream(filePath.split("/", -1)).anyMatch(segment -> segment.isBlank() || segment.equals(".") || segment.equals(".."))) {
            throw new IllegalArgumentException("Issue file path is unsafe.");
        }

        Path source = root.resolve(relativePath).normalize();

        if (!source.startsWith(root)) {
            throw new IllegalArgumentException("Issue file path is outside the repository.");
        }

        return source;
    }
}
