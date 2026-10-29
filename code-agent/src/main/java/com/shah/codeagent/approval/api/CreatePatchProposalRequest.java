package com.shah.codeagent.approval.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreatePatchProposalRequest(
        @NotBlank @Size(max = 100) String repositoryId,
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 500_000) String patchContent
) {
}
