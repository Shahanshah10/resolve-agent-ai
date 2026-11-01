package com.shah.codeagent.scan;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.shah.codeagent.analysis.pmd.PmdAnalysisService;
import com.shah.codeagent.analysis.pmd.PmdFindingMapper;
import com.shah.codeagent.issue.service.IssueDiscoveryService;
import com.shah.codeagent.repository.RepositoryCheckoutService;
import com.shah.codeagent.repository.github.GitHubClient;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;

/** Durable worker: claims jobs atomically and uses expiring leases so crashed workers can be recovered. */
@Component
public class ScanWorker {
    private static final Logger log = LoggerFactory.getLogger(ScanWorker.class);
    private final ScanJobRepository jobs;
    private final RepositoryRegistrationRepository repositories;
    private final RepositoryScanRepository scans;
    private final GitHubClient github;
    private final IssueDiscoveryService issueDiscovery;
    private final RepositoryCheckoutService checkouts;
    private final PmdAnalysisService pmdAnalysis;
    private final PmdFindingMapper pmdMapper;
    private final String workerId = UUID.randomUUID().toString();
    private final int maxAttempts;

    public ScanWorker(ScanJobRepository jobs, RepositoryRegistrationRepository repositories, RepositoryScanRepository scans,
                      GitHubClient github, IssueDiscoveryService issueDiscovery, RepositoryCheckoutService checkouts,
                      PmdAnalysisService pmdAnalysis, PmdFindingMapper pmdMapper,
                      @Value("${code-agent.scans.max-attempts:3}") int maxAttempts) {
        this.jobs = jobs; this.repositories = repositories; this.scans = scans; this.github = github;
        this.issueDiscovery = issueDiscovery; this.checkouts = checkouts; this.pmdAnalysis = pmdAnalysis;
        this.pmdMapper = pmdMapper; this.maxAttempts = Math.max(1, maxAttempts);
    }

    @Scheduled(fixedDelayString = "${code-agent.scans.worker-delay-ms:1500}")
    public void poll() { processOne(); }

    public boolean processOne() {
        Instant now = Instant.now();
        ScanJob job = jobs.claimNext(workerId, now, now.plus(2, ChronoUnit.MINUTES));
        if (job == null) return false;
        String previousCorrelationId = MDC.get("correlationId");
        if (job.getCorrelationId() != null) MDC.put("correlationId", job.getCorrelationId());
        try {
            return process(job);
        } finally {
            if (previousCorrelationId == null) MDC.remove("correlationId");
            else MDC.put("correlationId", previousCorrelationId);
        }
    }

    private boolean process(ScanJob job) {
        RepositoryScan scan = new RepositoryScan(job.getRepositoryId(), job.getId(), Instant.now());
        scan = scans.save(scan);
        log.info("workflow_event action=scan_execution outcome=started repositoryId={} jobId={} correlationId={}",
                job.getRepositoryId(), job.getId(), MDC.get("correlationId"));
        try {
            var registration = repositories.findById(job.getRepositoryId())
                    .orElseThrow(() -> new IllegalStateException("Repository registration no longer exists."));
            if (!registration.isActive()) throw new IllegalStateException("Repository is inactive.");
            GitHubClient.ScanSnapshot githubSnapshot = github.discoverFindings(registration.getOwner(), registration.getName(), job.getRevisionHint());
            var findings = new ArrayList<>(githubSnapshot.findings());
            String revision = githubSnapshot.revision();
            String branch = githubSnapshot.branch();
            final String checkoutRevision;
            final String checkoutBranch;
            try (var checkout = checkouts.checkout(registration, revision)) {
                checkoutRevision = checkout.revision();
                checkoutBranch = checkout.branch();
                findings.addAll(pmdAnalysis.analyze(checkout.directory()).findings().stream()
                        .map(finding -> pmdMapper.map(finding, registration.getId(), checkoutRevision)).toList());
            }
            int count = issueDiscovery.persistFindings(registration.getId(), checkoutRevision, findings);
            scan.complete(checkoutRevision, checkoutBranch, count, Instant.now());
            scans.save(scan);
            job.markCompleted(scan.getId()); jobs.save(job);
            log.info("workflow_event action=scan_execution outcome=completed repositoryId={} jobId={} findingCount={} correlationId={}",
                    job.getRepositoryId(), job.getId(), count, MDC.get("correlationId"));
        } catch (Exception ex) {
            scan.fail("SCAN_FAILED", Instant.now()); scans.save(scan);
            String safeMessage = ex.getMessage() == null ? "Scan failed." : ex.getMessage().replaceAll("(?i)(token|authorization|password)\\s*[:=]\\s*\\S+", "$1=[REDACTED]");
            if (job.getAttempts() < maxAttempts) {
                // Reset to pending for bounded retry. The atomic lease claim prevents concurrent execution.
                job.setRetry(Instant.now().plusSeconds(Math.min(60L, 2L * job.getAttempts())));
                jobs.save(job);
            } else {
                job.markFailed("SCAN_FAILED", safeMessage.length() > 500 ? safeMessage.substring(0, 500) : safeMessage);
                jobs.save(job);
            }
            log.warn("workflow_event action=scan_execution outcome=failed jobId={} attempt={} correlationId={}",
                    job.getId(), job.getAttempts(), MDC.get("correlationId"));
        }
        return true;
    }
}
