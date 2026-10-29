package com.shah.codeagent.issue.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;

import org.eclipse.jgit.api.errors.GitAPIException;
import org.springframework.stereotype.Service;
import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.approval.service.ApprovalWorkflowService;
import com.shah.codeagent.issue.PatchProposalGenerator;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.patch.service.PatchPathValidator;
import com.shah.codeagent.repository.RepositoryCheckout;
import com.shah.codeagent.repository.RepositoryCheckoutService;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;

@Service
public class IssuePatchProposalService {
    private final CodeIssueRepository issues;
    private final RepositoryRegistrationRepository repositories;
    private final RepositoryCheckoutService checkouts;
    private final PatchProposalGenerator generator;
    private final PatchPathValidator patchValidator;
    private final ApprovalWorkflowService approvals;

    public IssuePatchProposalService(CodeIssueRepository issues,
                                     RepositoryRegistrationRepository repositories,
                                     RepositoryCheckoutService checkouts,
                                     PatchProposalGenerator generator,
                                     PatchPathValidator patchValidator,
                                     ApprovalWorkflowService approvals) {
        this.issues = issues;
        this.repositories = repositories;
        this.checkouts = checkouts;
        this.generator = generator;
        this.patchValidator = patchValidator;
        this.approvals = approvals;
    }

    public PatchProposal propose(String issueId, String actor)
            throws IOException, GitAPIException {
        var issue = issues.findById(requireText(issueId, "Issue ID is required."))
                .orElseThrow(() -> new IllegalArgumentException("Issue not found."));
        var repository = repositories.findById(issue.getRepositoryId())
                .filter(registration -> registration.isActive())
                .orElseThrow(() -> new IllegalArgumentException("Repository is missing or inactive."));
        String patch;
        try (RepositoryCheckout checkout = checkouts.checkout(repository, issue.getSourceRevision())) {
            Path source = validateSourcePath(checkout.directory(), issue.getFilePath());
            if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(source)) {
                throw new IllegalArgumentException("Issue source file is missing or is not a regular file.");
            }
            if (Files.size(source) > 200_000) throw new IllegalArgumentException("Issue source file exceeds proposal limit.");
            patch = generator.generate(issue, Files.readString(source, StandardCharsets.UTF_8));
        }
        patchValidator.validate(patch);
        return approvals.createProposal(issue.getRepositoryId(), issue.getId(), issue.getSourceRevision(),
                issue.getTitle(), patch, actor);
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(message);
        return value.trim();
    }

    private static Path validateSourcePath(Path root, String filePath) {
        if (filePath == null || filePath.isBlank() || filePath.startsWith("/") || filePath.contains("\\")) {
            throw new IllegalArgumentException("Issue file path must be repository-relative.");
        }
        Path source = root.resolve(filePath).normalize();
        if (!source.startsWith(root) || java.util.Arrays.stream(filePath.split("/", -1))
                .anyMatch(segment -> segment.isBlank() || segment.equals(".") || segment.equals(".."))) {
            throw new IllegalArgumentException("Issue file path is unsafe.");
        }
        return source;
    }
}
