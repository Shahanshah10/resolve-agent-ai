package com.shah.codeagent.repository.service;

import java.time.Instant;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import com.shah.codeagent.repository.api.RegisterRepositoryRequest;
import com.shah.codeagent.repository.domain.GitHubRepositoryUrl;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.github.GitHubClient;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;

@Service
public class RepositoryRegistrationService {
    private final RepositoryRegistrationRepository repositories;
    private final GitHubClient github;

    public RepositoryRegistrationService(RepositoryRegistrationRepository repositories, GitHubClient github) {
        this.repositories = repositories;
        this.github = github;
    }

    public RepositoryRegistration register(RegisterRepositoryRequest request) {
        GitHubRepositoryUrl parsed = GitHubRepositoryUrl.parse(request.url());
        if (repositories.findByCanonicalUrl(parsed.canonicalUrl()).isPresent())
            throw new RepositoryConflictException("Repository is already registered.");
        validateCron(request.scanScheduleCron());
        GitHubClient.RepositoryMetadata metadata;
        try {
            metadata = github.getRepository(parsed.owner(), parsed.repository());
        } catch (Exception ex) {
            throw new RepositoryAccessException("GitHub repository could not be verified. Check the token and repository access.");
        }
        if (!metadata.canRead())
            throw new RepositoryAccessException("GitHub token does not have read access to this repository.");
        if (!metadata.canPush())
            throw new RepositoryAccessException("Repository registration requires push/admin permission for the configured delivery workflow.");
        var registration = new RepositoryRegistration(parsed.canonicalUrl(), metadata.owner(), metadata.name(), metadata.defaultBranch(),
                request.active() == null || request.active(), blankToNull(request.scanScheduleCron()), Instant.now());
        try {
            return repositories.save(registration);
        } catch (DuplicateKeyException race) {
            throw new RepositoryConflictException("Repository is already registered.");
        }
    }

    public List<RepositoryRegistration> list() {
        return repositories.findAll();
    }

    public RepositoryRegistration get(String id) {
        return repositories.findById(id).orElseThrow(() -> new RepositoryNotFoundException("Repository not found."));
    }

    public void delete(String id) {
        RepositoryRegistration repository = get(id);
        repository.setActive(false);
        repositories.save(repository);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static void validateCron(String cron) {
        if (cron == null || cron.isBlank()) return;
        try {
            org.springframework.scheduling.support.CronExpression.parse(cron);
            if (!cron.trim().startsWith("0 ")) throw new IllegalArgumentException();
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("scanScheduleCron must be a valid Spring six-field cron expression with seconds set to 0.");
        }
    }

    public static class RepositoryConflictException extends RuntimeException {
        public RepositoryConflictException(String m) {
            super(m);
        }
    }

    public static class RepositoryAccessException extends RuntimeException {
        public RepositoryAccessException(String m) {
            super(m);
        }
    }

    public static class RepositoryNotFoundException extends RuntimeException {
        public RepositoryNotFoundException(String m) {
            super(m);
        }
    }
}
