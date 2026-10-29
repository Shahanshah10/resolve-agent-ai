package com.shah.codeagent.scan;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;

class ScanJobServiceTest {
    private ScanJobRepository jobs;
    private RepositoryRegistrationRepository repositories;
    private ScanJobService service;
    private RepositoryRegistration repository;

    @BeforeEach
    void setUp() {
        jobs = mock(ScanJobRepository.class);
        repositories = mock(RepositoryRegistrationRepository.class);
        service = new ScanJobService(jobs, repositories);
        repository = new RepositoryRegistration("https://github.com/acme/app", "acme", "app", "main",
                true, null, Instant.now());
        repository.setId("repo-1");
        when(repositories.findById("repo-1")).thenReturn(Optional.of(repository));
    }

    @Test
    void requiresAnExistingActiveRepository() {
        assertThrows(ScanJobService.ResourceNotFoundException.class,
                () -> service.enqueue("missing", null, "MANUAL", null));
        repository.setActive(false);
        assertThrows(IllegalStateException.class,
                () -> service.enqueue("repo-1", null, "MANUAL", null));
        verifyNoInteractions(jobs);
    }

    @Test
    void createsJobWithGeneratedKeyForBlankIdempotencyKey() {
        when(jobs.save(any(ScanJob.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ScanJob created = service.enqueue("repo-1", "  ", "MANUAL", "revision");
        assertNotNull(created.getIdempotencyKey());
        assertFalse(created.getIdempotencyKey().isBlank());
        assertEquals("revision", created.getRevisionHint());
        assertEquals(ScanJobStatus.PENDING, created.getStatus());
        verify(jobs).findByRepositoryIdAndIdempotencyKey(eq("repo-1"), anyString());
    }

    @Test
    void trimsProvidedKeyAndReturnsExistingJob() {
        ScanJob existing = new ScanJob("repo-1", "key", "MANUAL", null, Instant.now());
        when(jobs.findByRepositoryIdAndIdempotencyKey("repo-1", "key")).thenReturn(Optional.of(existing));
        assertSame(existing, service.enqueue("repo-1", " key ", "MANUAL", null));
        verify(jobs, never()).save(any());
    }

    @Test
    void rejectsKeysLongerThanLimit() {
        assertThrows(IllegalArgumentException.class,
                () -> service.enqueue("repo-1", "x".repeat(201), "MANUAL", null));
        verifyNoInteractions(jobs);
    }

    @Test
    void createsJobWhenKeyIsNotAlreadyPresent() {
        when(jobs.save(any(ScanJob.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ScanJob created = service.enqueue("repo-1", "once", "WEBHOOK", null);
        assertEquals("once", created.getIdempotencyKey());
        assertEquals("WEBHOOK", created.getTrigger());
        verify(jobs).save(created);
    }

    @Test
    void recoversFromDuplicateKeyRaceByReturningWinner() {
        ScanJob winner = new ScanJob("repo-1", "race", "MANUAL", null, Instant.now());
        when(jobs.save(any(ScanJob.class))).thenThrow(new DuplicateKeyException("duplicate"));
        when(jobs.findByRepositoryIdAndIdempotencyKey("repo-1", "race"))
                .thenReturn(Optional.empty(), Optional.of(winner));
        assertSame(winner, service.enqueue("repo-1", "race", "MANUAL", null));
    }

    @Test
    void propagatesDuplicateKeyRaceWhenWinnerCannotBeLoaded() {
        DuplicateKeyException race = new DuplicateKeyException("duplicate");
        when(jobs.save(any(ScanJob.class))).thenThrow(race);
        when(jobs.findByRepositoryIdAndIdempotencyKey("repo-1", "race")).thenReturn(Optional.empty());
        assertSame(race, assertThrows(DuplicateKeyException.class,
                () -> service.enqueue("repo-1", "race", "MANUAL", null)));
    }
}
