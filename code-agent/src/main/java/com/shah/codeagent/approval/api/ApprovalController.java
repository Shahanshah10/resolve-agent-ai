package com.shah.codeagent.approval.api;

import com.shah.codeagent.approval.domain.ApprovalRequest;
import com.shah.codeagent.approval.service.ApprovalWorkflowService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/approvals")
public class ApprovalController {
    private final ApprovalWorkflowService service;

    public ApprovalController(ApprovalWorkflowService service) {
        this.service = service;
    }

    @GetMapping("/{approvalId}")
    public ApprovalResponse get(@PathVariable String approvalId, Authentication authentication) {
        return ApprovalResponse.from(service.getApproval(approvalId, authentication.getName()));
    }

    @PostMapping("/{approvalId}/decision")
    public ApprovalResponse decide(@PathVariable String approvalId, @Valid @RequestBody DecideApprovalRequest request,
                                   Authentication authentication) {
        ApprovalRequest result = service.decide(approvalId, request.token(), authentication.getName(), request.decision(), request.comment());
        return ApprovalResponse.from(result);
    }
}
