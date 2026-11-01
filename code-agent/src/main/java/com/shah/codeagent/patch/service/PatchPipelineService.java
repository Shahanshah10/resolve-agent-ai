package com.shah.codeagent.patch.service;

import com.shah.codeagent.approval.domain.PatchProposal;
import com.shah.codeagent.approval.persistence.PatchProposalRepository;
import com.shah.codeagent.patch.config.PatchPipelineProperties;
import com.shah.codeagent.patch.domain.PatchAuditEvent;
import com.shah.codeagent.patch.domain.PatchValidationJob;
import com.shah.codeagent.patch.domain.RepositoryPullRequest;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

@Service
public class PatchPipelineService {
    private static final Logger log = LoggerFactory.getLogger(PatchPipelineService.class);
    private final PatchProposalRepository proposals;
    private final RepositoryRegistrationRepository repositories;
    private final PatchValidationJobRepository jobs;
    private final PatchAuditRepository audits;
    private final PatchPathValidator pathValidator;
    private final SandboxRunner sandbox;
    private final GitHubPullRequestClient pullRequests;
    private final PatchPipelineProperties properties;

    public PatchPipelineService(PatchProposalRepository proposals, RepositoryRegistrationRepository repositories, PatchValidationJobRepository jobs, PatchAuditRepository audits, PatchPathValidator pathValidator, SandboxRunner sandbox, GitHubPullRequestClient pullRequests, PatchPipelineProperties properties) {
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
        return validateAndPublish(proposalId, actor, List.of(proposalId));
    }

    public PatchValidationJob validateAndPublishBatch(RepositoryPullRequest pullRequest,
                                                      List<PatchProposal> approvedProposals, String actor) {
        if (approvedProposals == null || approvedProposals.isEmpty())
            throw new PipelineException("At least one approved patch is required.");
        Set<String> changedPaths = new HashSet<>();
        List<String> patchesToApply = new java.util.ArrayList<>();
        for (PatchProposal source : approvedProposals) {
            if (!"APPROVED".equals(source.getStatus())
                    || !pullRequest.getRepositoryId().equals(source.getRepositoryId())
                    || !constantTimeEquals(sha256(source.getPatchContent()), source.getPatchHash())) {
                throw new PipelineException("Every patch must be approved and hash-verified for the same repository.");
            }
            Set<String> sourcePaths = pathValidator.validate(source.getPatchContent());
            if (sourcePaths.stream().anyMatch(path -> !changedPaths.add(path)))
                throw new PipelineException("Approved patches overlap in changed files and cannot share a pull request.");
            patchesToApply.add(source.getPatchContent());
        }
        String title = "[CodeAgent] " + approvedProposals.size() + " approved issue fixes";
        String body = "Human-approved issue patches.\n\nIssues: "
                + String.join(", ", pullRequest.getIssueIds()) + "\nProposals: "
                + String.join(", ", pullRequest.getProposalIds())
                + "\n\nThis pull request was created after isolated test execution. It is not merged or deployed automatically.";
        String batchManifest = approvedProposals.stream()
                .map(source -> source.getId() + ":" + source.getPatchHash())
                .collect(java.util.stream.Collectors.joining("\n"));
        PatchProposal combinedProposal = new PatchProposal(
                pullRequest.getId(), pullRequest.getRepositoryId(), title, batchManifest,
                sha256(batchManifest), actor, Instant.now());
        return validateAndPublish(combinedProposal, actor,
                approvedProposals.stream().map(PatchProposal::getId).toList(), patchesToApply);
    }

    private PatchValidationJob validateAndPublish(String proposalId, String actor, List<String> approvalSourceIds) {
        PatchProposal proposal = proposals.findById(proposalId)
                .orElseThrow(() -> new PipelineException("Proposal not found."));
        return validateAndPublish(proposal, actor, approvalSourceIds);
    }

    private PatchValidationJob validateAndPublish(PatchProposal proposal, String actor,
                                                  List<String> approvalSourceIds) {
        return validateAndPublish(proposal, actor, approvalSourceIds, List.of(proposal.getPatchContent()));
    }

    private PatchValidationJob validateAndPublish(PatchProposal proposal, String actor,
                                                  List<String> approvalSourceIds, List<String> patchesToApply) {
        String proposalId = proposal.getId();
        String actualHash = sha256(proposal.getPatchContent());
        Map<String, String> approvedHashes = new java.util.HashMap<>();
        for (String sourceId : approvalSourceIds) {
            PatchProposal source = proposals.findById(sourceId)
                    .orElseThrow(() -> new PipelineException("Approved proposal not found."));
            if (sourceId.equals(proposalId)) {
                approvedHashes.put(sourceId, source.getPatchHash());
                continue;
            }
            if (!"APPROVED".equals(source.getStatus())
                    || !constantTimeEquals(source.getPatchHash(), sha256(source.getPatchContent()))) {
                throw new PipelineException("Every source patch must remain approved and hash-verified.");
            }
            approvedHashes.put(sourceId, source.getPatchHash());
        }
        if (!"APPROVED".equals(proposal.getStatus()))
            return preflightFailure(proposal, actor, actualHash, "NOT_APPROVED", "Only fully approved proposals can enter validation.");
        if (!constantTimeEquals(actualHash, proposal.getPatchHash()))
            return preflightFailure(proposal, actor, actualHash, "PATCH_HASH_MISMATCH", "Patch content hash does not match the approved hash.");
        var priorSuccess = jobs.findFirstByProposalIdAndStatusInOrderByCreatedAtDesc(proposalId, java.util.List.of("PULL_REQUEST_CREATED"));
        if (priorSuccess.isPresent()) return priorSuccess.get();
        if (properties.getGithubToken() == null || properties.getGithubToken().isBlank())
            return preflightFailure(proposal, actor, actualHash, "GITHUB_TOKEN_MISSING", "GITHUB_TOKEN is required for branch and pull request creation.");
        long patchBytes = patchesToApply.stream()
                .mapToLong(patch -> patch.getBytes(StandardCharsets.UTF_8).length).sum();
        if (patchBytes > properties.getMaxPatchBytes())
            return preflightFailure(proposal, actor, actualHash, "PATCH_TOO_LARGE", "Patch exceeds configured size limit.");

        PatchValidationJob job = jobs.save(new PatchValidationJob(proposalId, actualHash, actor, Instant.now()));
        Instant started = Instant.now();
        job.start(started);
        jobs.save(job);
        log.info("workflow_event action=patch_validation outcome=started proposalId={} jobId={} correlationId={}",
                proposalId, job.getId(), MDC.get("correlationId"));
        audit(job, actor, "VALIDATION_STARTED", actualHash, "Approved patch hash verified.");
        Path temp = null;
        try {
            for (String patch : patchesToApply) pathValidator.validate(patch);
            RepositoryRegistration repo = repositories.findById(proposal.getRepositoryId()).filter(RepositoryRegistration::isActive).orElseThrow(() -> new PipelineException("Repository is missing or inactive."));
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
            for (int index = 0; index < patchesToApply.size(); index++) {
                applyPatch(temp, patchesToApply.get(index), index);
            }
            GitProcess.run(temp, properties.getGitTimeout(), "add", "-N", "--", ".");
            String diffBeforeTests = sha256(GitProcess.run(temp, properties.getGitTimeout(), "diff", "--binary", "HEAD"));
            SandboxRunner.Result testResult = sandbox.runTests(temp);
            job.recordTestResult(testResult.passed(), testResult.exitCode(), testResult.timedOut());
            jobs.save(job);

            if (testResult.timedOut()) {
                throw new PipelineException(
                        "Sandbox tests exceeded timeout; no pull request was created.");
            }

            if (!testResult.passed()) {
                throw new PipelineException(
                        "Sandbox tests failed. "
                                + "Exit code=" + testResult.exitCode()
                                + ". No pull request was created.");
            }
            GitProcess.run(temp, properties.getGitTimeout(), "add", "-N", "--", ".");
            String diffAfterTests = sha256(GitProcess.run(temp, properties.getGitTimeout(), "diff", "--binary", "HEAD"));
            if (!constantTimeEquals(diffBeforeTests, diffAfterTests))
                throw new PipelineException("Test execution modified tracked or untracked source files; refusing to publish.");
            // Re-read persisted proposal immediately before commit to detect concurrent tampering or status changes.
            for (String sourceId : approvalSourceIds) {
                PatchProposal latest = proposals.findById(sourceId)
                        .orElseThrow(() -> new PipelineException("Approved proposal disappeared during validation."));
                if (!"APPROVED".equals(latest.getStatus())
                        || !constantTimeEquals(approvedHashes.get(sourceId), latest.getPatchHash())
                        || !constantTimeEquals(approvedHashes.get(sourceId), sha256(latest.getPatchContent()))) {
                    throw new PipelineException("Approved patch hash or approval state changed during validation.");
                }
            }
            try (Git git = Git.open(temp.toFile())) {
                git.add().addFilepattern(".").call();
                git.commit().setMessage("CodeAgent approved patch: " + proposal.getTitle()).setAuthor("CodeAgent AI", "codeagent@localhost").call();
                // Push exactly one generated branch; never push the checked-out default/protected branch.
                git.push().setRefSpecs(new RefSpec("refs/heads/" + branch + ":refs/heads/" + branch)).setCredentialsProvider(new UsernamePasswordCredentialsProvider("x-access-token", properties.getGithubToken())).setTimeout((int) Math.max(1, properties.getGitTimeout().toSeconds())).call();
            }
            GitHubPullRequestClient.PullRequestDetails createdPullRequest =
                    pullRequests.createPullRequestDetails(repo.getOwner(), repo.getName(), branch,
                            repo.getDefaultBranch(), "[CodeAgent] " + proposal.getTitle(),
                            "Human-approved patch.\n\nProposal: " + proposalId
                                    + "\nApproved patch SHA-256: `" + actualHash + "`\nValidation job: " + job.getId()
                                    + "\n\nThis pull request was created after isolated test execution. It is not merged or deployed automatically.");
            job.passed(branch, createdPullRequest.number(), createdPullRequest.url(), Instant.now());
            jobs.save(job);
            audit(job, actor, "PULL_REQUEST_CREATED", actualHash, createdPullRequest.url());
            log.info("workflow_event action=patch_validation outcome=pull_request_created proposalId={} jobId={} correlationId={}",
                    proposalId, job.getId(), MDC.get("correlationId"));
            return job;
        } catch (Exception ex) {
            String code = ex instanceof PatchPathValidator.UnsafePatchException ? "UNSAFE_PATCH" : ex instanceof PipelineException ? "VALIDATION_FAILED" : "PIPELINE_ERROR";
            job.failed(code, ex.getMessage(), Instant.now());
            jobs.save(job);
            audit(job, actor, "VALIDATION_FAILED", actualHash, code + ": " + ex.getMessage());
            log.warn("workflow_event action=patch_validation outcome=failed proposalId={} jobId={} failureCode={} correlationId={}",
                    proposalId, job.getId(), code, MDC.get("correlationId"));
            return job;
        } finally {
            if (temp != null) deleteTree(temp);
        }
    }

    void applyPatch(Path repository, String patch, int index) throws IOException {
        Path patchFile = Files.createTempFile(repository, "codeagent-approved-" + index + "-", ".patch");
        Files.writeString(patchFile, patch, StandardCharsets.UTF_8);
        try {
            GitProcess.run(repository, properties.getGitTimeout(), "apply", "--check",
                    "--whitespace=error-all", "--", patchFile.getFileName().toString());
            GitProcess.run(repository, properties.getGitTimeout(), "apply", "--whitespace=error-all",
                    patchFile.getFileName().toString());
        } finally {
            Files.deleteIfExists(patchFile);
        }
    }


    private PatchValidationJob preflightFailure(PatchProposal proposal, String actor, String actualHash, String code, String message) {
        Instant now = Instant.now();
        PatchValidationJob job = jobs.save(new PatchValidationJob(proposal.getId(), proposal.getPatchHash(), actor, now));
        job.start(now);
        job.failed(code, message, now);
        jobs.save(job);
        audit(job, actor, code, proposal.getPatchHash(), "actualSha256=" + actualHash + "; " + message);
        log.warn("workflow_event action=patch_validation outcome=preflight_failed proposalId={} jobId={} failureCode={} correlationId={}",
                proposal.getId(), job.getId(), code, MDC.get("correlationId"));
        return job;
    }

    public PatchValidationJob getJob(String id, String actor) {
        PatchValidationJob job = jobs.findById(id).orElseThrow(() -> new PipelineException("Validation job not found."));
        if (!job.getRequestedBy().equals(actor))
            throw new org.springframework.security.access.AccessDeniedException("Validation job belongs to a different user.");
        return job;
    }

    private void cloneRepository(RepositoryRegistration repo, Path directory) throws Exception {
        var command = Git.cloneRepository().setURI("https://github.com/" + repo.getOwner() + "/" + repo.getName() + ".git").setDirectory(directory.toFile()).setBranch(repo.getDefaultBranch()).setTimeout((int) Math.max(1, properties.getGitTimeout().toSeconds()));
        command.setCredentialsProvider(new UsernamePasswordCredentialsProvider("x-access-token", properties.getGithubToken()));
        try (Git ignored = command.call()) { /* clone complete; close handle */ }
    }

    private void audit(PatchValidationJob job, String actor, String event, String hash, String detail) {
        audits.save(new PatchAuditEvent(job.getId(), job.getProposalId(), actor, event, hash, detail == null ? "No details" : detail.substring(0, Math.min(500, detail.length())), Instant.now()));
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


    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }

        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

}
