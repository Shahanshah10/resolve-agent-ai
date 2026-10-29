package com.shah.codeagent.scan;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;

class ScheduledScanEnqueuerTest {
    private RepositoryRegistrationRepository repositories;
    private ScanJobService jobs;
    private ScheduledScanEnqueuer enqueuer;

    @BeforeEach
    void setUp() {
        repositories = mock(RepositoryRegistrationRepository.class);
        jobs = mock(ScanJobService.class);
        enqueuer = new ScheduledScanEnqueuer(repositories, jobs);
    }

    @Test
    void enqueuesDueSchedulesAndStoresLastScheduledMinute() {
        RepositoryRegistration due = repository("due", "* * * * * *", null);
        when(repositories.findByActiveTrue()).thenReturn(List.of(due));
        enqueuer.enqueueDueScans();
        verify(jobs).enqueue(eq("due"), startsWith("scheduled:"), eq("SCHEDULED"), isNull());
        verify(repositories).save(due);
        org.junit.jupiter.api.Assertions.assertNotNull(due.getLastScheduledScanAt());
    }

    @Test
    void skipsMissingBlankNonDueAndAlreadyScheduledEntries() {
        Instant now = Instant.now();
        RepositoryRegistration missing = repository("missing", null, null);
        RepositoryRegistration blank = repository("blank", "  ", null);
        RepositoryRegistration notDue = repository("not-due", "0 0 0 1 1 *", null);
        RepositoryRegistration alreadyScheduled = repository("already", "* * * * * *", now.plusSeconds(60));
        when(repositories.findByActiveTrue()).thenReturn(
                List.of(missing, blank, notDue, alreadyScheduled));
        enqueuer.enqueueDueScans();
        verifyNoInteractions(jobs);
        verify(repositories, never()).save(any());
    }

    @Test
    void rejectsMalformedCronExpression() {
        when(repositories.findByActiveTrue()).thenReturn(List.of(repository("invalid", "not a cron", null)));
        assertThrows(IllegalArgumentException.class, enqueuer::enqueueDueScans);
        verifyNoInteractions(jobs);
    }

    private RepositoryRegistration repository(String id, String cron, Instant lastScheduledAt) {
        RepositoryRegistration result = new RepositoryRegistration(
                "https://github.com/acme/" + id, "acme", id, "main", true, cron, Instant.now());
        result.setId(id);
        result.setLastScheduledScanAt(lastScheduledAt);
        return result;
    }
}
