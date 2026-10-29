package com.shah.codeagent.repository.domain;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("repository_registrations")
public class RepositoryRegistration {
    @Id private String id;
    @Indexed(unique = true, name = "canonical_url")
    private String canonicalUrl;
    private String owner;
    private String name;
    private String defaultBranch;
    private boolean active;
    private String scanScheduleCron;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant lastScheduledScanAt;
    @Version private Long version;

    public RepositoryRegistration() {}

    public RepositoryRegistration(String canonicalUrl, String owner, String name, String defaultBranch,
                                  boolean active, String scanScheduleCron, Instant now) {
        this.canonicalUrl = canonicalUrl;
        this.owner = owner;
        this.name = name;
        this.defaultBranch = defaultBranch;
        this.active = active;
        this.scanScheduleCron = scanScheduleCron;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public String getId() { return id; }
    public String getCanonicalUrl() { return canonicalUrl; }
    public String getOwner() { return owner; }
    public String getName() { return name; }
    public String getDefaultBranch() { return defaultBranch; }
    public boolean isActive() { return active; }
    public String getScanScheduleCron() { return scanScheduleCron; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getLastScheduledScanAt() { return lastScheduledScanAt; }
    public Long getVersion() { return version; }
    public void setId(String id) { this.id = id; }
    public void setDefaultBranch(String defaultBranch) { this.defaultBranch = defaultBranch; }
    public void setActive(boolean active) { this.active = active; this.updatedAt = Instant.now(); }
    public void setLastScheduledScanAt(Instant value) { this.lastScheduledScanAt = value; }
}
