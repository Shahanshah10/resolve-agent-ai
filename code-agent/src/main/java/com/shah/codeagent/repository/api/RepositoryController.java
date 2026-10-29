package com.shah.codeagent.repository.api;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.service.RepositoryRegistrationService;
import com.shah.codeagent.scan.ScanJob;
import com.shah.codeagent.scan.ScanJobService;

@RestController
@RequestMapping("/api/v1/repositories")
public class RepositoryController {
    private final RepositoryRegistrationService registrations;
    private final ScanJobService scans;

    public RepositoryController(RepositoryRegistrationService registrations, ScanJobService scans) {
        this.registrations = registrations;
        this.scans = scans;
    }

    @PostMapping
    public ResponseEntity<RepositoryRegistration> register(@Valid @RequestBody RegisterRepositoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(registrations.register(request));
    }

    @GetMapping
    public List<RepositoryRegistration> list() {
        return registrations.list();
    }

    @GetMapping("/{repositoryId}")
    public RepositoryRegistration get(@PathVariable String repositoryId) {
        return registrations.get(repositoryId);
    }

    @DeleteMapping("/{repositoryId}")
    public ResponseEntity<Void> deactivate(@PathVariable String repositoryId) {
        registrations.delete(repositoryId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{repositoryId}/scans")
    public ResponseEntity<ScanJob> scan(@PathVariable String repositoryId,
                                        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        ScanJob job = scans.enqueue(repositoryId, idempotencyKey, "MANUAL", null);
        return ResponseEntity.accepted().body(job);
    }
}
