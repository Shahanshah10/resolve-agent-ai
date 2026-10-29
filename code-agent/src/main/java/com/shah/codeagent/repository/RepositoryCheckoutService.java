package com.shah.codeagent.repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.shah.codeagent.repository.domain.RepositoryRegistration;

@Service
public class RepositoryCheckoutService {
    private final String githubToken;

    public RepositoryCheckoutService(@Value("${code-agent.github.api-token:}") String githubToken) {
        this.githubToken = githubToken == null ? "" : githubToken.trim();
    }

    public RepositoryCheckout checkout(RepositoryRegistration repository, String revisionHint)
            throws IOException, GitAPIException {
        if (repository == null || !repository.isActive()) {
            throw new IllegalArgumentException("Repository is missing or inactive.");
        }
        if (repository.getCanonicalUrl() == null || repository.getCanonicalUrl().isBlank()) {
            throw new IllegalArgumentException("Repository URL is missing.");
        }
        Path directory = Files.createTempDirectory("codeagent-repository-");
        try {
            var clone = Git.cloneRepository()
                    .setURI(repository.getCanonicalUrl())
                    .setDirectory(directory.toFile())
                    .setBranch(repository.getDefaultBranch());
            if (!githubToken.isBlank()) {
                clone.setCredentialsProvider(new UsernamePasswordCredentialsProvider("x-access-token", githubToken));
            }
            try (Git git = clone.call()) {
                if (revisionHint != null && !revisionHint.isBlank()) {
                    ObjectId revision = git.getRepository().resolve(revisionHint.trim());
                    if (revision == null) throw new IllegalArgumentException("Revision does not exist in repository checkout.");
                    git.checkout().setName(revision.getName()).setStartPoint(revision.getName()).call();
                }
                ObjectId head = git.getRepository().resolve("HEAD^{commit}");
                if (head == null) throw new IllegalStateException("Repository checkout has no commit.");
                return new RepositoryCheckout(directory.toAbsolutePath().normalize(), head.name(),
                        repository.getDefaultBranch());
            }
        } catch (IOException | GitAPIException | RuntimeException exception) {
            RepositoryCheckoutCleaner.delete(directory, 64);
            throw exception;
        }
    }
}
