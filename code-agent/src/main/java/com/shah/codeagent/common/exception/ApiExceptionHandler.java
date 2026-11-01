package com.shah.codeagent.common.exception;

import java.net.URI;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import com.shah.codeagent.repository.service.RepositoryRegistrationService;
import com.shah.codeagent.scan.ScanJobService;
import com.shah.codeagent.scan.ScanJobController;
import com.shah.codeagent.approval.service.ApprovalWorkflowService;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidation(MethodArgumentNotValidException exception) {
        log.warn("api_exception status={} type={} correlationId={}", HttpStatus.BAD_REQUEST.value(),
                exception.getClass().getSimpleName(), MDC.get("correlationId"));
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Request validation failed");
        problem.setType(URI.create("https://codeagent.invalid/problems/validation"));
        problem.setDetail("One or more request fields are invalid.");
        problem.setProperty("errors", exception.getBindingResult().getFieldErrors().stream()
                .map(error -> Map.of("field", error.getField(), "message", error.getDefaultMessage() == null ? "Invalid value" : error.getDefaultMessage())).toList());
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail handleBadRequest(IllegalArgumentException exception) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid request", exception.getMessage(), exception);
    }

    @ExceptionHandler(RepositoryRegistrationService.RepositoryConflictException.class)
    ProblemDetail handleConflict(RuntimeException exception) {
        return problem(HttpStatus.CONFLICT, "Repository conflict", exception.getMessage(), exception);
    }

    @ExceptionHandler(RepositoryRegistrationService.RepositoryAccessException.class)
    ProblemDetail handleForbidden(RuntimeException exception) {
        return problem(HttpStatus.FORBIDDEN, "Repository access denied", exception.getMessage(), exception);
    }

    @ExceptionHandler({RepositoryRegistrationService.RepositoryNotFoundException.class, ScanJobService.ResourceNotFoundException.class, ScanJobController.ScanNotFoundException.class})
    ProblemDetail handleNotFound(RuntimeException exception) {
        return problem(HttpStatus.NOT_FOUND, "Resource not found", "The requested resource does not exist.", exception);
    }

    @ExceptionHandler(IllegalStateException.class)
    ProblemDetail handleState(IllegalStateException exception) {
        return problem(HttpStatus.CONFLICT, "Operation not permitted", exception.getMessage(), exception);
    }

    @ExceptionHandler({ApprovalWorkflowService.ApprovalNotFoundException.class, ApprovalWorkflowService.ProposalNotFoundException.class})
    ProblemDetail handleApprovalNotFound(RuntimeException exception) {
        return problem(HttpStatus.NOT_FOUND, "Approval resource not found",
                "The requested approval resource does not exist.", exception);
    }

    @ExceptionHandler(ApprovalWorkflowService.InvalidApprovalTokenException.class)
    ProblemDetail handleInvalidApprovalToken(RuntimeException exception) {
        return problem(HttpStatus.UNAUTHORIZED, "Invalid approval token", "The approval token is invalid.", exception);
    }

    @ExceptionHandler(ApprovalWorkflowService.ExpiredApprovalTokenException.class)
    ProblemDetail handleExpiredApprovalToken(RuntimeException exception) {
        return problem(HttpStatus.GONE, "Approval token expired", "Request a new approval notification.", exception);
    }

    @ExceptionHandler(ApprovalWorkflowService.ApprovalConflictException.class)
    ProblemDetail handleApprovalConflict(RuntimeException exception) {
        return problem(HttpStatus.CONFLICT, "Approval conflict", exception.getMessage(), exception);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    ProblemDetail handleDuplicate(DuplicateKeyException exception) {
        return problem(HttpStatus.CONFLICT, "Duplicate resource",
                "A resource with the same unique key already exists.", exception);
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception exception) {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error",
                "The request could not be completed.", exception);
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail, Exception exception) {
        if (status.is5xxServerError()) {
            log.error("api_exception status={} type={} correlationId={}", status.value(),
                    exception.getClass().getSimpleName(), MDC.get("correlationId"));
        } else {
            log.warn("api_exception status={} type={} correlationId={}", status.value(),
                    exception.getClass().getSimpleName(), MDC.get("correlationId"));
        }
        ProblemDetail p = ProblemDetail.forStatus(status);
        p.setTitle(title);
        p.setDetail(detail == null || detail.isBlank() ? title : detail);
        p.setType(URI.create("https://codeagent.invalid/problems/" + status.value()));
        return p;
    }
}
