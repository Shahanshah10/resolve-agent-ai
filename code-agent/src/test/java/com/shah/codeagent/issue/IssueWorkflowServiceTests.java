package com.shah.codeagent.issue;

import com.shah.codeagent.issue.domain.CodeIssue;
import com.shah.codeagent.issue.domain.IssueReviewAuditEvent;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.issue.persistence.IssueReviewAuditRepository;
import com.shah.codeagent.issue.service.IssueWorkflowService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class IssueWorkflowServiceTests {
    @Test
    void newIssuesRemainExcludedUntilAReviewerIncludesThem() {
        assertEquals("EXCLUDE", issue("issue-1").getReviewDecision());
    }

    @Test
    void proposalEligibilityRequiresExplicitInclusion() {
        IssueWorkflowService service = new IssueWorkflowService(mock(CodeIssueRepository.class),
                mock(IssueReviewAuditRepository.class), mock(MongoTemplate.class));
        assertThrows(IllegalStateException.class, () -> service.requireEligibleForProposal(issue("issue-1")));
    }

    @Test
    void reviewRecordsDecisionAndRetriesIdempotently() {
        CodeIssueRepository issues = mock(CodeIssueRepository.class);
        IssueReviewAuditRepository audits = mock(IssueReviewAuditRepository.class);
        MongoTemplate mongo = mock(MongoTemplate.class);
        CodeIssue issue = issue("issue-1");
        when(issues.findById("issue-1")).thenReturn(Optional.of(issue));
        when(audits.findByIdempotencyKeyAndIssueId("review-1", "issue-1")).thenReturn(Optional.empty());
        when(audits.save(any(IssueReviewAuditEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(CodeIssue.class)))
                .thenReturn(issue);
        IssueWorkflowService service = new IssueWorkflowService(issues, audits, mongo);

        var result = service.review("review-1",
                List.of(new IssueWorkflowService.ReviewDecision("issue-1", "INCLUDE", "Approved")), "reviewer");

        assertEquals("APPLIED", result.getFirst().status());
        ArgumentCaptor<IssueReviewAuditEvent> event = ArgumentCaptor.forClass(IssueReviewAuditEvent.class);
        verify(audits, times(2)).save(event.capture());
        assertTrue(event.getAllValues().getLast().isApplied());

        IssueReviewAuditEvent saved = event.getAllValues().getLast();
        when(audits.findByIdempotencyKeyAndIssueId("review-1", "issue-1")).thenReturn(Optional.of(saved));
        assertEquals("APPLIED", service.review("review-1",
                List.of(new IssueWorkflowService.ReviewDecision("issue-1", "INCLUDE", "Approved")),
                "reviewer").getFirst().status());
        verify(mongo, times(1)).findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(CodeIssue.class));
    }

    @Test
    void refusesToReuseIdempotencyKeyForDifferentDecisionBeforeChangingIssue() {
        CodeIssueRepository issues = mock(CodeIssueRepository.class);
        IssueReviewAuditRepository audits = mock(IssueReviewAuditRepository.class);
        MongoTemplate mongo = mock(MongoTemplate.class);
        IssueReviewAuditEvent prior = new IssueReviewAuditEvent(
                "review-1", "issue-1", "repo-1", "EXCLUDE", null, "reviewer", Instant.now());
        when(audits.findByIdempotencyKeyAndIssueId("review-1", "issue-1")).thenReturn(Optional.of(prior));

        IssueWorkflowService service = new IssueWorkflowService(issues, audits, mongo);
        assertThrows(IllegalStateException.class, () -> service.review("review-1",
                List.of(new IssueWorkflowService.ReviewDecision("issue-1", "INCLUDE", null)), "reviewer"));
        verifyNoInteractions(issues, mongo);
    }

    @Test
    void lockedIssuesCannotBeIncludedInAnotherPullRequest() {
        CodeIssueRepository issues = mock(CodeIssueRepository.class);
        IssueReviewAuditRepository audits = mock(IssueReviewAuditRepository.class);
        MongoTemplate mongo = mock(MongoTemplate.class);
        CodeIssue issue = issue("issue-1");
        when(issues.findById("issue-1")).thenReturn(Optional.of(issue));
        when(audits.findByIdempotencyKeyAndIssueId("review-1", "issue-1")).thenReturn(Optional.empty());
        when(audits.save(any(IssueReviewAuditEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(CodeIssue.class)))
                .thenReturn(null);

        var result = new IssueWorkflowService(issues, audits, mongo).review("review-1",
                List.of(new IssueWorkflowService.ReviewDecision("issue-1", "INCLUDE", null)), "reviewer");

        assertEquals("REJECTED", result.getFirst().status());
        assertTrue(result.getFirst().error().contains("locked"));
        verify(mongo).findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(CodeIssue.class));
    }

    private static CodeIssue issue(String id) {
        CodeIssue issue = new CodeIssue("repo-1", "revision", "rule", "title", "description",
                "src/App.java", null, "HIGH", null, "test", "fingerprint", Instant.now());
        ReflectionTestUtils.setField(issue, "id", id);
        return issue;
    }
}
