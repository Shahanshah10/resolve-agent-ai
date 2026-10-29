package com.shah.codeagent.scan;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;

@Component
public class ScheduledScanEnqueuer {
    private final RepositoryRegistrationRepository repositories;
    private final ScanJobService jobs;
    public ScheduledScanEnqueuer(RepositoryRegistrationRepository repositories, ScanJobService jobs) { this.repositories = repositories; this.jobs = jobs; }

    @Scheduled(cron = "${code-agent.scans.scheduler-cron:0 * * * * *}")
    public void enqueueDueScans() {
        Instant now = Instant.now();
        Instant minute = now.truncatedTo(ChronoUnit.MINUTES);
        ZonedDateTime minuteUtc = minute.atZone(ZoneOffset.UTC);
        for (var repository : repositories.findByActiveTrue()) {
            String cron = repository.getScanScheduleCron();
            if (cron == null || cron.isBlank()) continue;
            if (!Objects.equals(CronExpression.parse(cron).next(minuteUtc.minusSeconds(1)), minuteUtc)) continue;
            if (repository.getLastScheduledScanAt() != null && !repository.getLastScheduledScanAt().isBefore(minute)) continue;
            jobs.enqueue(repository.getId(), "scheduled:" + minute, "SCHEDULED", null);
            repository.setLastScheduledScanAt(minute);
            repositories.save(repository);
        }
    }
}
