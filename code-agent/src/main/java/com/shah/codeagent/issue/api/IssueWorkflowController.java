package com.shah.codeagent.issue.api;

import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.approval.persistence.PatchProposalRepository;
import org.eclipse.jgit.api.errors.GitAPIException;
import com.shah.codeagent.issue.domain.CodeIssue;
import com.shah.codeagent.issue.domain.IssueReviewAuditEvent;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.issue.persistence.IssueReviewAuditRepository;
import com.shah.codeagent.issue.service.IssuePatchProposalService;
import com.shah.codeagent.issue.service.IssueWorkflowService;
import com.shah.codeagent.patch.service.PatchPathValidator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/v1/issues")
public class IssueWorkflowController {
    private static final List<String> ACTIVE_PROPOSAL_STATUSES =
            List.of("PENDING_APPROVAL", "APPROVED", "VALIDATING", "PR_CREATED");

    private final CodeIssueRepository issues;
    private final IssueReviewAuditRepository reviewAudits;
    private final IssueWorkflowService workflow;
    private final IssuePatchProposalService proposals;
    private final PatchProposalRepository patchProposals;

    public IssueWorkflowController(CodeIssueRepository issues, IssueReviewAuditRepository reviewAudits,
                                   IssueWorkflowService workflow, IssuePatchProposalService proposals,
                                   PatchProposalRepository patchProposals) {
        this.issues = issues;
        this.reviewAudits = reviewAudits;
        this.workflow = workflow;
        this.proposals = proposals;
        this.patchProposals = patchProposals;
    }

    @PutMapping("/reviews")
    public List<IssueWorkflowService.ReviewResult> review(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody ReviewRequest request,
            Authentication authentication) {
        return workflow.review(idempotencyKey, request.decisions().stream()
                .map(item -> new IssueWorkflowService.ReviewDecision(
                        item.issueId(), item.decision(), item.comment())).toList(), authentication.getName());
    }

    @PostMapping("/proposals")
    @ResponseStatus(HttpStatus.MULTI_STATUS)
    public List<ProposalGenerationResult> generateIncluded(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody GenerateProposalsRequest request,
            Authentication authentication) {
        if (idempotencyKey.isBlank() || idempotencyKey.length() > 200)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid Idempotency-Key is required.");
        List<ProposalGenerationResult> results = new ArrayList<>();
        var notificationBatch = proposals.newProposalNotificationBatch();
        for (String issueId : request.issueIds()) {
            CodeIssue issue = issues.findById(issueId).orElse(null);
            if (issue == null) {
                results.add(new ProposalGenerationResult(issueId, "REJECTED", null, "Issue not found."));
                continue;
            }
            if (!"INCLUDE".equals(issue.getReviewDecision()) || issue.isLocked()
                    || "MERGED".equals(issue.getStatus())) {
                results.add(new ProposalGenerationResult(issueId, "REJECTED", null,
                        "Only active, unlocked issues explicitly included in review can be fixed."));
                continue;
            }
            PatchProposal existing = patchProposals
                    .findFirstByIssueIdAndSourceRevisionAndStatusInOrderByCreatedAtDesc(
                            issueId, issue.getSourceRevision(), ACTIVE_PROPOSAL_STATUSES)
                    .orElse(null);
            if (existing != null) {
                results.add(new ProposalGenerationResult(issueId, "EXISTING", existing.getId(), null));
                continue;
            }
            try {
                PatchProposal generated = proposals.propose(issueId, authentication.getName(), notificationBatch);
                results.add(new ProposalGenerationResult(issueId, "GENERATED", generated.getId(), null));
            } catch (PatchPathValidator.UnsafePatchException exception) {
                results.add(new ProposalGenerationResult(issueId, "MANUAL_REVIEW", null,
                        "Generated patch was rejected by safety validation: " + exception.getMessage()));
            } catch (java.io.IOException | GitAPIException | IllegalArgumentException | IllegalStateException exception) {
                String message = exception.getMessage() == null ? "Patch generation failed."
                        : exception.getMessage().substring(0, Math.min(500, exception.getMessage().length()));
                results.add(new ProposalGenerationResult(issueId, "FAILED", null, message));
            }
        }
        proposals.sendProposalNotifications(notificationBatch);
        return List.copyOf(results);
    }

    @GetMapping("/merged")
    public Page<CodeIssue> merged(@RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "50") int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100),
                Sort.by(Sort.Direction.DESC, "mergedAt"));
        return issues.findByStatus("MERGED", pageable);
    }

    @GetMapping("/{issueId}/review-history")
    public List<IssueReviewAuditEvent> reviewHistory(@PathVariable String issueId) {
        if (!issues.existsById(issueId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Issue not found.");
        return reviewAudits.findByIssueIdOrderByOccurredAtDesc(issueId);
    }

    public record ReviewRequest(@NotEmpty @Size(max = 100) List<@Valid ReviewDecisionRequest> decisions) {
    }

    public record ReviewDecisionRequest(@NotBlank @Size(max = 200) String issueId,
                                        @NotBlank @Size(max = 20) String decision,
                                        @Size(max = 2000) String comment) {
    }

    public record GenerateProposalsRequest(@NotEmpty @Size(max = 100) List<@NotBlank String> issueIds) {
    }

    public record ProposalGenerationResult(String issueId, String status, String proposalId, String error) {
    }
}
