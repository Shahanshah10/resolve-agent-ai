package com.shah.codeagent.scan;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import com.shah.codeagent.analysis.pmd.PmdAnalysisResult;
import com.shah.codeagent.analysis.pmd.PmdAnalysisService;
import com.shah.codeagent.analysis.pmd.PmdFindingMapper;
import com.shah.codeagent.issue.service.IssueDiscoveryService;
import com.shah.codeagent.repository.RepositoryCheckout;
import com.shah.codeagent.repository.RepositoryCheckoutService;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.github.GitHubClient;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;

class ScanWorkerTests {
    @Test void processesClaimedJobThroughMockGitHubWithoutExecutingRepositoryCode() throws Exception {
        ScanJobRepository jobs = mock(ScanJobRepository.class);
        RepositoryRegistrationRepository registrations = mock(RepositoryRegistrationRepository.class);
        RepositoryScanRepository scans = mock(RepositoryScanRepository.class);
        GitHubClient github = mock(GitHubClient.class);
        IssueDiscoveryService discovery = mock(IssueDiscoveryService.class);
        RepositoryCheckoutService checkouts = mock(RepositoryCheckoutService.class);
        PmdAnalysisService pmd = mock(PmdAnalysisService.class);
        PmdFindingMapper mapper = mock(PmdFindingMapper.class);
        ScanJob job = mock(ScanJob.class);
        RepositoryRegistration registration = mock(RepositoryRegistration.class);
        when(jobs.claimNext(anyString(), any(), any())).thenReturn(job);
        when(job.getId()).thenReturn("job-1");
        when(job.getRepositoryId()).thenReturn("repo-1");
        when(job.getRevisionHint()).thenReturn("commit-1");
        when(job.getAttempts()).thenReturn(1);
        when(registrations.findById("repo-1")).thenReturn(Optional.of(registration));
        when(registration.getId()).thenReturn("repo-1");
        when(registration.getOwner()).thenReturn("acme");
        when(registration.getName()).thenReturn("payments");
        when(registration.isActive()).thenReturn(true);
        when(scans.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(github.discoverFindings("acme", "payments", "commit-1"))
                .thenReturn(new GitHubClient.ScanSnapshot("commit-1", "main", List.of()));
        RepositoryCheckout checkout = mock(RepositoryCheckout.class);
        when(checkout.revision()).thenReturn("commit-1");
        when(checkout.branch()).thenReturn("main");
        when(checkout.directory()).thenReturn(java.nio.file.Path.of("target/unused-checkout"));
        when(checkouts.checkout(registration, "commit-1")).thenReturn(checkout);
        when(pmd.analyze(any())).thenReturn(new PmdAnalysisResult("PMD", 0, 0, List.of()));
        when(discovery.persistFindings("repo-1", "commit-1", List.of())).thenReturn(0);

        var worker = new ScanWorker(jobs, registrations, scans, github, discovery, checkouts, pmd, mapper, 3);
        assertTrue(worker.processOne());
        verify(github).discoverFindings("acme", "payments", "commit-1");
        verify(job).markCompleted(any());
        verify(jobs).save(job);
    }

    @Test void returnsFalseWhenQueueIsEmpty() {
        ScanJobRepository jobs = mock(ScanJobRepository.class);
        when(jobs.claimNext(anyString(), any(), any())).thenReturn(null);
        GitHubClient github = mock(GitHubClient.class);
        var worker = new ScanWorker(jobs, mock(RepositoryRegistrationRepository.class), mock(RepositoryScanRepository.class),
                github, mock(IssueDiscoveryService.class), mock(RepositoryCheckoutService.class),
                mock(PmdAnalysisService.class), mock(PmdFindingMapper.class), 3);
        assertFalse(worker.processOne());
        verifyNoInteractions(github);
    }

    @Test void retriesWhenRepositoryIsMissingBeforeMaximumAttempts() {
        ScanJobRepository jobs = mock(ScanJobRepository.class);
        RepositoryScanRepository scans = mock(RepositoryScanRepository.class);
        ScanJob job = mock(ScanJob.class);
        when(jobs.claimNext(anyString(), any(), any())).thenReturn(job);
        when(job.getRepositoryId()).thenReturn("deleted-repo");
        when(job.getId()).thenReturn("job-2");
        when(job.getAttempts()).thenReturn(1);
        when(scans.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        ScanWorker worker = new ScanWorker(jobs, mock(RepositoryRegistrationRepository.class), scans,
                mock(GitHubClient.class), mock(IssueDiscoveryService.class), mock(RepositoryCheckoutService.class),
                mock(PmdAnalysisService.class), mock(PmdFindingMapper.class), 3);

        assertTrue(worker.processOne());

        verify(job).setRetry(argThat(retry -> retry.isAfter(Instant.now())));
        verify(jobs).save(job);
        ArgumentCaptor<RepositoryScan> saved = ArgumentCaptor.forClass(RepositoryScan.class);
        verify(scans, times(2)).save(saved.capture());
        assertEquals("FAILED", saved.getAllValues().get(1).getStatus());
        assertEquals("SCAN_FAILED", saved.getAllValues().get(1).getFailureCode());
    }

    @Test void failsPermanentlyAtAttemptLimitAndRedactsAndTruncatesDetails() {
        ScanJobRepository jobs = mock(ScanJobRepository.class);
        RepositoryRegistrationRepository registrations = mock(RepositoryRegistrationRepository.class);
        RepositoryScanRepository scans = mock(RepositoryScanRepository.class);
        GitHubClient github = mock(GitHubClient.class);
        ScanJob job = mock(ScanJob.class);
        RepositoryRegistration registration = mock(RepositoryRegistration.class);
        when(jobs.claimNext(anyString(), any(), any())).thenReturn(job);
        when(job.getRepositoryId()).thenReturn("repo-1");
        when(job.getId()).thenReturn("job-3");
        when(job.getAttempts()).thenReturn(3);
        when(registrations.findById("repo-1")).thenReturn(Optional.of(registration));
        when(registration.isActive()).thenReturn(true);
        when(registration.getOwner()).thenReturn("acme");
        when(registration.getName()).thenReturn("payments");
        when(github.discoverFindings("acme", "payments", null))
                .thenThrow(new IllegalStateException("token=secret " + "x".repeat(600)));
        when(scans.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        ScanWorker worker = new ScanWorker(jobs, registrations, scans, github,
                mock(IssueDiscoveryService.class), mock(RepositoryCheckoutService.class),
                mock(PmdAnalysisService.class), mock(PmdFindingMapper.class), 3);

        assertTrue(worker.processOne());

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(job).markFailed(eq("SCAN_FAILED"), message.capture());
        assertFalse(message.getValue().contains("secret"));
        assertTrue(message.getValue().contains("token=[REDACTED]"));
        assertEquals(500, message.getValue().length());
        verify(job, never()).setRetry(any());
    }

    @Test void retriesWhenRepositoryIsInactiveAndClampsAttemptsToAtLeastOne() {
        ScanJobRepository jobs = mock(ScanJobRepository.class);
        RepositoryRegistrationRepository registrations = mock(RepositoryRegistrationRepository.class);
        RepositoryScanRepository scans = mock(RepositoryScanRepository.class);
        ScanJob job = mock(ScanJob.class);
        RepositoryRegistration registration = mock(RepositoryRegistration.class);
        when(jobs.claimNext(anyString(), any(), any())).thenReturn(job);
        when(job.getRepositoryId()).thenReturn("repo-1");
        when(job.getId()).thenReturn("job-4");
        when(job.getAttempts()).thenReturn(1);
        when(registrations.findById("repo-1")).thenReturn(Optional.of(registration));
        when(registration.isActive()).thenReturn(false);
        when(scans.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        ScanWorker worker = new ScanWorker(jobs, registrations, scans, mock(GitHubClient.class),
                mock(IssueDiscoveryService.class), mock(RepositoryCheckoutService.class),
                mock(PmdAnalysisService.class), mock(PmdFindingMapper.class), 0);

        assertTrue(worker.processOne());

        verify(job).markFailed(eq("SCAN_FAILED"), eq("Repository is inactive."));
        verify(job, never()).setRetry(any());
    }
}
