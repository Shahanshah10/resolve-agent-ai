package com.shah.codeagent.patch.api;

import com.shah.codeagent.patch.domain.RepositoryPullRequest;
import com.shah.codeagent.patch.service.RepositoryPullRequestService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/issues/pull-requests")
public class RepositoryPullRequestController {
    private final RepositoryPullRequestService pullRequests;

    public RepositoryPullRequestController(RepositoryPullRequestService pullRequests) {
        this.pullRequests = pullRequests;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RepositoryPullRequest create(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                        @Valid @RequestBody CreateRequest request,
                                        Authentication authentication) {
        return pullRequests.create(request.repositoryId(), idempotencyKey,
                request.proposalIds(), authentication.getName());
    }

    @GetMapping
    public List<RepositoryPullRequest> history(@RequestParam String repositoryId) {
        return pullRequests.history(repositoryId);
    }

    @PutMapping("/{pullRequestId}/release")
    public RepositoryPullRequest release(@PathVariable String pullRequestId, Authentication authentication) {
        return pullRequests.release(pullRequestId, authentication.getName());
    }

    public record CreateRequest(@NotBlank @Size(max = 200) String repositoryId,
                                @NotEmpty @Size(max = 100) List<@NotBlank String> proposalIds) {
    }
}
