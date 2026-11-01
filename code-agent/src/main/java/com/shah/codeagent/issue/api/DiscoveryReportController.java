package com.shah.codeagent.issue.api;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import com.shah.codeagent.issue.service.IssueDiscoveryService;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
import com.shah.codeagent.repository.service.RepositoryRegistrationService;
import com.shah.codeagent.repository.github.GitHubClient.RawFinding;

@RestController
@RequestMapping("/api/v1/repositories/{repositoryId}/discovery-reports")
public class DiscoveryReportController {
    private final RepositoryRegistrationRepository repositories;
    private final IssueDiscoveryService discovery;

    public DiscoveryReportController(RepositoryRegistrationRepository repositories, IssueDiscoveryService discovery) {
        this.repositories = repositories;
        this.discovery = discovery;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ReportAccepted submit(@PathVariable String repositoryId, @Valid @RequestBody DiscoveryReportRequest request) {
        var repository = repositories.findById(repositoryId).orElseThrow(() -> new RepositoryRegistrationService.RepositoryNotFoundException("Repository not found."));
        if (!repository.isActive()) throw new IllegalStateException("Repository is inactive.");
        List<RawFinding> findings = request.findings().stream().map(f -> new RawFinding(f.ruleId(), f.title(), f.description(), f.filePath(),
                f.severity(), f.confidence(), f.evidence(), request.source(), f.fingerprint(), f.lineNumber())).toList();
        int count = discovery.persistFindings(repositoryId, request.revision(), findings);
        return new ReportAccepted(repositoryId, request.revision(), request.source(), findings.size(), count);
    }

    public record ReportAccepted(String repositoryId, String revision, String source, int submittedFindings,
                                 int processedFindings) {
    }
}
