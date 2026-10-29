package com.shah.codeagent.patch.api;

import com.shah.codeagent.patch.domain.PatchValidationJob;
import com.shah.codeagent.patch.service.PatchPipelineService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/patch-proposals")
public class PatchValidationController {
    private final PatchPipelineService service;

    public PatchValidationController(PatchPipelineService service) {
        this.service = service;
    }

    @PostMapping("/{proposalId}/validate-and-publish")
    public ValidationJobResponse validateAndPublish(@PathVariable String proposalId, Authentication authentication) {
        return ValidationJobResponse.from(service.validateAndPublish(proposalId, authentication.getName()));
    }


    public record ValidationJobResponse(String jobId, String proposalId, String status, String approvedPatchHash,
                                        String branchName, String pullRequestUrl, String failureCode,
                                        String failureMessage, String requestedBy, Instant createdAt,
                                        Instant startedAt, Instant finishedAt, int attempts) {
        static ValidationJobResponse from(PatchValidationJob j) {
            return new ValidationJobResponse(j.getId(), j.getProposalId(), j.getStatus(), j.getApprovedPatchHash(),
                    j.getBranchName(), j.getPullRequestUrl(), j.getFailureCode(), j.getFailureMessage(),
                    j.getRequestedBy(), j.getCreatedAt(), j.getStartedAt(), j.getFinishedAt(), j.getAttempts());
        }
    }
}
