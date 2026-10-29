package com.shah.codeagent.common.exception;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import com.shah.codeagent.approval.service.ApprovalWorkflowService;
import com.shah.codeagent.repository.service.RepositoryRegistrationService;
import com.shah.codeagent.scan.ScanJobController;
import com.shah.codeagent.scan.ScanJobService;

class ApiExceptionHandlerTest {
    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void mapsValidationErrorsWithAndWithoutMessagesToBadRequest() {
        MethodArgumentNotValidException exception = mock(MethodArgumentNotValidException.class);
        BindingResult result = mock(BindingResult.class);
        when(exception.getBindingResult()).thenReturn(result);
        when(result.getFieldErrors()).thenReturn(List.of(
                new FieldError("request", "name", null, false, null, null, "must not be blank"),
                new FieldError("request", "owner", null, false, null, null, null)));

        var problem = handler.handleValidation(exception);

        assertEquals(400, problem.getStatus());
        assertEquals("Request validation failed", problem.getTitle());
        assertEquals(2, ((List<?>) problem.getProperties().get("errors")).size());
        assertTrue(problem.getProperties().get("errors").toString().contains("Invalid value"));
    }

    @Test
    void mapsBadRequestConflictForbiddenAndNotFoundExceptions() {
        assertStatus(HttpStatus.BAD_REQUEST, handler.handleBadRequest(new IllegalArgumentException("bad input")));
        assertStatus(HttpStatus.CONFLICT, handler.handleConflict(
                new RepositoryRegistrationService.RepositoryConflictException("duplicate")));
        assertStatus(HttpStatus.FORBIDDEN, handler.handleForbidden(
                new RepositoryRegistrationService.RepositoryAccessException("denied")));
        assertStatus(HttpStatus.NOT_FOUND, handler.handleNotFound(
                new RepositoryRegistrationService.RepositoryNotFoundException("hidden")));
        assertStatus(HttpStatus.NOT_FOUND, handler.handleNotFound(new ScanJobService.ResourceNotFoundException("hidden")));
        assertStatus(HttpStatus.NOT_FOUND, handler.handleNotFound(new ScanJobController.ScanNotFoundException()));
        assertStatus(HttpStatus.CONFLICT, handler.handleState(new IllegalStateException("blocked")));
    }

    @Test
    void mapsApprovalAndDuplicateExceptionsToSafeStatuses() {
        assertStatus(HttpStatus.NOT_FOUND, handler.handleApprovalNotFound(
                new ApprovalWorkflowService.ApprovalNotFoundException()));
        assertStatus(HttpStatus.NOT_FOUND, handler.handleApprovalNotFound(
                new ApprovalWorkflowService.ProposalNotFoundException()));
        assertStatus(HttpStatus.UNAUTHORIZED, handler.handleInvalidApprovalToken(
                new ApprovalWorkflowService.InvalidApprovalTokenException()));
        assertStatus(HttpStatus.GONE, handler.handleExpiredApprovalToken(
                new ApprovalWorkflowService.ExpiredApprovalTokenException()));
        assertStatus(HttpStatus.CONFLICT, handler.handleApprovalConflict(
                new ApprovalWorkflowService.ApprovalConflictException("already decided")));
        assertStatus(HttpStatus.CONFLICT, handler.handleDuplicate(new DuplicateKeyException("db details")));
    }

    @Test
    void hidesUnexpectedExceptionDetailsAndUsesTitleForBlankDetails() {
        var unexpected = handler.handleUnexpected(new RuntimeException("sensitive internal detail"));
        assertStatus(HttpStatus.INTERNAL_SERVER_ERROR, unexpected);
        assertEquals("The request could not be completed.", unexpected.getDetail());
        var missingDetail = handler.handleBadRequest(new IllegalArgumentException(" "));
        assertEquals("Invalid request", missingDetail.getDetail());
    }

    private void assertStatus(HttpStatus expected, org.springframework.http.ProblemDetail actual) {
        assertEquals(expected.value(), actual.getStatus());
        assertNotNull(actual.getType());
        assertNotNull(actual.getTitle());
        assertNotNull(actual.getDetail());
    }
}
