package com.shah.codeagent.approval.api;

import com.shah.codeagent.approval.domain.ApprovalDecision;
import com.shah.codeagent.approval.domain.ApprovalRequest;
import com.shah.codeagent.approval.service.ApprovalWorkflowService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class ApprovalControllerTest {
    private final ApprovalWorkflowService service = mock(ApprovalWorkflowService.class);
    private final ApprovalController controller = new ApprovalController(service);

    @Test
    void getReturnsApprovalResponseForAuthenticatedUser() {
        ApprovalRequest approval = new ApprovalRequest("proposal", "reviewer", "reviewer@example.com",
                "token-hash", "patch-hash", Instant.now().plusSeconds(60), Instant.now());
        when(service.getApproval("approval-1", "reviewer")).thenReturn(approval);

        ApprovalResponse response = controller.get("approval-1",
                UsernamePasswordAuthenticationToken.authenticated("reviewer", "credentials", java.util.List.of()));

        assertEquals("proposal", response.proposalId());
        assertEquals("reviewer", response.reviewerUsername());
        verify(service).getApproval("approval-1", "reviewer");
    }

    @Test
    void decideForwardsRequestAndAuthenticatedUser() {
        ApprovalRequest approval = new ApprovalRequest("proposal", "reviewer", "reviewer@example.com",
                "token-hash", "patch-hash", Instant.now().plusSeconds(60), Instant.now());
        when(service.decide("approval-1", "raw-token", "reviewer", ApprovalDecision.APPROVE, "approved"))
                .thenReturn(approval);

        ApprovalResponse response = controller.decide("approval-1",
                new DecideApprovalRequest("raw-token", ApprovalDecision.APPROVE, "approved"),
                UsernamePasswordAuthenticationToken.authenticated("reviewer", "credentials", java.util.List.of()));

        assertEquals("proposal", response.proposalId());
        verify(service).decide("approval-1", "raw-token", "reviewer", ApprovalDecision.APPROVE, "approved");
    }
}
