package com.shah.codeagent.patch.service;

import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.approval.persistence.PatchProposalRepository;
import com.shah.codeagent.patch.config.PatchPipelineProperties;
import com.shah.codeagent.patch.domain.PatchAuditEvent;
import com.shah.codeagent.patch.domain.PatchValidationJob;
import com.shah.codeagent.patch.git.GitHubPullRequestClient;
import com.shah.codeagent.patch.git.GitProcess;
import com.shah.codeagent.patch.persistence.PatchAuditRepository;
import com.shah.codeagent.patch.persistence.PatchValidationJobRepository;
import com.shah.codeagent.patch.sandbox.SandboxRunner;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.eclipse.jgit.transport.RefSpec;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.UUID;
import java.util.stream.Stream;

@Service
public class PatchPipelineService {
    private final PatchProposalRepository proposals;
    private final RepositoryRegistrationRepository repositories;
    private final PatchValidationJobRepository jobs;
    private final PatchAuditRepository audits;
    private final PatchPathValidator pathValidator;
    private final SandboxRunner sandbox;
    private final GitHubPullRequestClient pullRequests;
    private final PatchPipelineProperties properties;

    public PatchPipelineService(PatchProposalRepository proposals, RepositoryRegistrationRepository repositories,
                                PatchValidationJobRepository jobs, PatchAuditRepository audits,
                                PatchPathValidator pathValidator, SandboxRunner sandbox,
                                GitHubPullRequestClient pullRequests, PatchPipelineProperties properties) {
        this.proposals = proposals;
        this.repositories = repositories;
        this.jobs = jobs;
        this.audits = audits;
        this.pathValidator = pathValidator;
        this.sandbox = sandbox;
        this.pullRequests = pullRequests;
        this.properties = properties;
    }

    public PatchValidationJob validateAndPublish(String proposalId, String actor) {
        PatchProposal proposal = proposals.findById(proposalId).orElseThrow(() -> new PipelineException("Proposal not found."));
        String actualHash = sha256(proposal.getPatchContent());
        if (!"APPROVED".equals(proposal.getStatus()))
            return preflightFailure(proposal, actor, actualHash, "NOT_APPROVED", "Only fully approved proposals can enter validation.");
        if (constantTimeEquals(actualHash, proposal.getPatchHash()))
            return preflightFailure(proposal, actor, actualHash, "PATCH_HASH_MISMATCH", "Patch content hash does not match the approved hash.");
        var priorSuccess = jobs.findFirstByProposalIdAndStatusInOrderByCreatedAtDesc(proposalId, java.util.List.of("PULL_REQUEST_CREATED"));
        if (priorSuccess.isPresent()) return priorSuccess.get();
        if (properties.getGithubToken() == null || properties.getGithubToken().isBlank())
            return preflightFailure(proposal, actor, actualHash, "GITHUB_TOKEN_MISSING", "GITHUB_TOKEN is required for branch and pull request creation.");
        if (proposal.getPatchContent().getBytes(StandardCharsets.UTF_8).length > properties.getMaxPatchBytes())
            return preflightFailure(proposal, actor, actualHash, "PATCH_TOO_LARGE", "Patch exceeds configured size limit.");

        PatchValidationJob job = jobs.save(new PatchValidationJob(proposalId, actualHash, actor, Instant.now()));
        Instant started = Instant.now();
        job.start(started);
        jobs.save(job);
        audit(job, actor, "VALIDATION_STARTED", actualHash, "Approved patch hash verified.");
        Path temp = null;
        try {
            pathValidator.validate(proposal.getPatchContent());
            RepositoryRegistration repo = repositories.findById(proposal.getRepositoryId())
                    .filter(RepositoryRegistration::isActive).orElseThrow(() -> new PipelineException("Repository is missing or inactive."));
            if (repo.getDefaultBranch() == null || repo.getDefaultBranch().isBlank())
                throw new PipelineException("Repository default branch is not configured.");
            String branch = safeBranch(properties.getBranchPrefix() + job.getId().substring(0, Math.min(8, job.getId().length())) + "-" + UUID.randomUUID().toString().substring(0, 8));
            temp = Files.createTempDirectory("codeagent-patch-");
            cloneRepository(repo, temp);
            String baseBranch = GitProcess.run(temp, properties.getGitTimeout(), "branch", "--show-current").trim();
            if (!baseBranch.equals(repo.getDefaultBranch())) {
                throw new PipelineException("Clone did not check out the repository's configured default branch.");
            }
            if (baseBranch.equals(branch))
                throw new PipelineException("Generated branch name conflicts with base branch.");
            try (Git git = Git.open(temp.toFile())) {
                git.checkout().setCreateBranch(true).setName(branch).setStartPoint("origin/" + repo.getDefaultBranch()).call();
            }
            // Write the approved diff to a temporary file and pass it as an argument; no shell interpolation is used.
            Path patchFile = temp.resolve(".codeagent-approved.patch");
            Files.writeString(patchFile, proposal.getPatchContent(), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            try {
                GitProcess.run(temp, properties.getGitTimeout(), "apply", "--check", "--whitespace=error-all", patchFile.getFileName().toString());
                GitProcess.run(temp, properties.getGitTimeout(), "apply", "--whitespace=error-all", patchFile.getFileName().toString());
            } finally {
                Files.deleteIfExists(patchFile);
            }
            GitProcess.run(temp, properties.getGitTimeout(), "add", "-N", "--", ".");
            String diffBeforeTests = sha256(GitProcess.run(temp, properties.getGitTimeout(), "diff", "--binary", "HEAD"));
            SandboxRunner.Result testResult = sandbox.runTests(temp);
            if (testResult.timedOut())
                throw new PipelineException("Sandbox tests exceeded timeout; no pull request was created.");
            if (!testResult.passed())
                throw new PipelineException("Sandbox tests failed; no pull request was created. Exit code=" + testResult.exitCode());
            GitProcess.run(temp, properties.getGitTimeout(), "add", "-N", "--", ".");
            String diffAfterTests = sha256(GitProcess.run(temp, properties.getGitTimeout(), "diff", "--binary", "HEAD"));
            if (constantTimeEquals(diffBeforeTests, diffAfterTests))
                throw new PipelineException("Test execution modified tracked or untracked source files; refusing to publish.");
            // Re-read persisted proposal immediately before commit to detect concurrent tampering or status changes.
            PatchProposal latest = proposals.findById(proposalId).orElseThrow(() -> new PipelineException("Proposal disappeared during validation."));
            if (!"APPROVED".equals(latest.getStatus())
                    || constantTimeEquals(actualHash, latest.getPatchHash())
                    || constantTimeEquals(actualHash, sha256(latest.getPatchContent()))) {
                throw new PipelineException("Approved patch hash or approval state changed during validation.");
            }
            try (Git git = Git.open(temp.toFile())) {
                git.add().addFilepattern(".").call();
                git.commit().setMessage("CodeAgent approved patch: " + proposal.getTitle()).setAuthor("CodeAgent AI", "codeagent@localhost").call();
                // Push exactly one generated branch; never push the checked-out default/protected branch.
                git.push().setRefSpecs(new RefSpec("refs/heads/" + branch + ":refs/heads/" + branch))
                        .setCredentialsProvider(new UsernamePasswordCredentialsProvider("x-access-token", properties.getGithubToken()))
                        .setTimeout((int) Math.max(1, properties.getGitTimeout().toSeconds())).call();
            }
            String prUrl = pullRequests.createPullRequest(repo.getOwner(), repo.getName(), branch, repo.getDefaultBranch(),
                    "[CodeAgent] " + proposal.getTitle(), "Human-approved patch.\n\nProposal: " + proposalId +
                            "\nApproved patch SHA-256: `" + actualHash + "`\nValidation job: " + job.getId() +
                            "\n\nThis pull request was created after isolated test execution. It is not merged or deployed automatically.");
            job.passed(branch, prUrl, Instant.now());
            jobs.save(job);
            audit(job, actor, "PULL_REQUEST_CREATED", actualHash, prUrl);
            return job;
        } catch (Exception ex) {
            String code = ex instanceof PatchPathValidator.UnsafePatchException ? "UNSAFE_PATCH" :
                    ex instanceof PipelineException ? "VALIDATION_FAILED" : "PIPELINE_ERROR";
            job.failed(code, ex.getMessage(), Instant.now());
            jobs.save(job);
            audit(job, actor, "VALIDATION_FAILED", actualHash, code + ": " + ex.getMessage());
            return job;
        } finally {
            if (temp != null) deleteTree(temp);
        }
    }


    private PatchValidationJob preflightFailure(PatchProposal proposal, String actor, String actualHash, String code, String message) {
        Instant now = Instant.now();
        PatchValidationJob job = jobs.save(new PatchValidationJob(proposal.getId(), proposal.getPatchHash(), actor, now));
        job.start(now);
        job.failed(code, message, now);
        jobs.save(job);
        audit(job, actor, code, proposal.getPatchHash(), "actualSha256=" + actualHash + "; " + message);
        return job;
    }

    public PatchValidationJob getJob(String id, String actor) {
        PatchValidationJob job = jobs.findById(id).orElseThrow(() -> new PipelineException("Validation job not found."));
        if (!job.getRequestedBy().equals(actor))
            throw new org.springframework.security.access.AccessDeniedException("Validation job belongs to a different user.");
        return job;
    }

    private void cloneRepository(RepositoryRegistration repo, Path directory) throws Exception {
        var command = Git.cloneRepository().setURI("https://github.com/" + repo.getOwner() + "/" + repo.getName() + ".git")
                .setDirectory(directory.toFile()).setBranch(repo.getDefaultBranch())
                .setTimeout((int) Math.max(1, properties.getGitTimeout().toSeconds()));
        command.setCredentialsProvider(new UsernamePasswordCredentialsProvider("x-access-token", properties.getGithubToken()));
        try (Git ignored = command.call()) { /* clone complete; close handle */ }
    }

    private void audit(PatchValidationJob job, String actor, String event, String hash, String detail) {
        audits.save(new PatchAuditEvent(job.getId(), job.getProposalId(), actor, event, hash,
                detail == null ? "No details" : detail.substring(0, Math.min(500, detail.length())), Instant.now()));
    }

    private static String safeBranch(String branch) {
        return branch.replaceAll("[^A-Za-z0-9._/-]", "-").replaceAll("/+$", "");
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        return a == null || b == null || !MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static void deleteTree(Path path) {
        try (Stream<Path> stream = Files.walk(path)) {
            stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        } catch (
                IOException ignored) { /* temporary directory cleanup is best effort; no repository content is retained by design */ }
    }

    public static class PipelineException extends RuntimeException {
        public PipelineException(String message) {
            super(message);
        }
    }
}
