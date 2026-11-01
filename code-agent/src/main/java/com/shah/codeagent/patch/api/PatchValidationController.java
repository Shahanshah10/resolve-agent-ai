package com.shah.codeagent.patch.api;

import com.shah.codeagent.patch.domain.PatchValidationJob;
import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.approval.persistence.PatchProposalRepository;
import com.shah.codeagent.patch.persistence.PatchValidationJobRepository;
import com.shah.codeagent.patch.service.RepositoryPullRequestService;
import com.shah.codeagent.patch.service.PatchPipelineService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/patch-proposals")
public class PatchValidationController {
    private final PatchPipelineService service;
    private final RepositoryPullRequestService repositoryPullRequests;
    private final PatchProposalRepository proposals;
    private final PatchValidationJobRepository jobs;

//    public PatchValidationController(PatchPipelineService service) {
//        this(service, null, null, null);
//    }

    public PatchValidationController(PatchPipelineService service,
                                     RepositoryPullRequestService repositoryPullRequests,
                                     PatchProposalRepository proposals,
                                     PatchValidationJobRepository jobs) {
        this.service = service;
        this.repositoryPullRequests = repositoryPullRequests;
        this.proposals = proposals;
        this.jobs = jobs;
    }

    @PostMapping("/{proposalId}/validate-and-publish")
    public ValidationJobResponse validateAndPublish(@PathVariable String proposalId, Authentication authentication) {
        if (proposals == null || repositoryPullRequests == null || jobs == null) {
            return ValidationJobResponse.from(service.validateAndPublish(proposalId, authentication.getName()));
        }

        PatchProposal proposal = proposals.findById(proposalId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Proposal not found."));
        if (proposal.getIssueId() == null)
            return ValidationJobResponse.from(service.validateAndPublish(proposalId, authentication.getName()));
        var pullRequest = repositoryPullRequests.create(proposal.getRepositoryId(),
                "legacy-single-" + proposalId, java.util.List.of(proposalId), authentication.getName());
        if (pullRequest.getValidationJobId() == null)
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "Pull request execution has no recorded validation job.");
        PatchValidationJob job = jobs.findById(pullRequest.getValidationJobId())
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT, "Pull request execution has no recorded validation job."));
        return ValidationJobResponse.from(job);
    }


    public record ValidationJobResponse(String jobId, String proposalId, String status, String approvedPatchHash,
                                        String branchName, String pullRequestUrl, String failureCode,
                                        String failureMessage, String requestedBy, Instant createdAt,
                                        Instant startedAt, Instant finishedAt, int attempts, Boolean testsPassed,
                                        Integer testExitCode, Boolean testTimedOut) {
        static ValidationJobResponse from(PatchValidationJob j) {
            return new ValidationJobResponse(j.getId(), j.getProposalId(), j.getStatus(), j.getApprovedPatchHash(),
                    j.getBranchName(), j.getPullRequestUrl(), j.getFailureCode(), j.getFailureMessage(),
                    j.getRequestedBy(), j.getCreatedAt(), j.getStartedAt(), j.getFinishedAt(), j.getAttempts(),
                    j.getTestsPassed(), j.getTestExitCode(), j.getTestTimedOut());
        }
    }
}
