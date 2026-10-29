package com.shah.codeagent.approval.api;

import com.shah.codeagent.approval.domain.ApprovalDecision;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DecideApprovalRequest(
        @NotBlank @Size(max = 200) String token,
        @NotNull ApprovalDecision decision,
        @Size(max = 2000) String comment
) {
}
