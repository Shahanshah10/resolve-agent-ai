package com.shah.codeagent.patch.api;

import com.shah.codeagent.approval.api.CreatePatchProposalRequest;
import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.approval.persistence.PatchProposalRepository;
import com.shah.codeagent.approval.service.ApprovalWorkflowService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/patch-proposals")
public class PatchProposalController {
    private final ApprovalWorkflowService service;
    private final PatchProposalRepository proposals;

    public PatchProposalController(ApprovalWorkflowService service, PatchProposalRepository proposals) {
        this.service = service;
        this.proposals = proposals;
    }

    @GetMapping
    public java.util.List<PatchProposalResponse> list() {
        return proposals.findAll().stream().map(PatchProposalController::response).toList();
    }

    @GetMapping("/{proposalId}/diff")
    public PatchDiffResponse diff(@PathVariable String proposalId) {
        PatchProposal proposal = proposals.findById(proposalId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Patch proposal not found."));
        return new PatchDiffResponse(proposal.getId(), proposal.getPatchHash(),
                proposal.getAiExplanation(), proposal.getPatchContent());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PatchProposalResponse create(@Valid @RequestBody CreatePatchProposalRequest request, Authentication authentication) {
        PatchProposal p = service.createProposal(request.repositoryId(), request.title(), request.patchContent(), authentication.getName());
        return response(p);
    }

    private static PatchProposalResponse response(PatchProposal p) {
        return new PatchProposalResponse(p.getId(), p.getRepositoryId(), p.getIssueId(), p.getSourceRevision(),
                p.getTitle(), p.getPatchHash(), p.getStatus(), p.getCreatedAt());
    }

    public record PatchProposalResponse(String proposalId, String repositoryId, String issueId,
                                        String sourceRevision, String title, String patchHash,
                                        String status, Instant createdAt) {
    }

    public record PatchDiffResponse(String proposalId, String patchHash, String aiExplanation, String patchContent) {
    }
}
