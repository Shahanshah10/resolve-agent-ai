package com.shah.codeagent.security.audit;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("security_audit_events")
public class SecurityAuditEvent {
    @Id private String id;
    @Indexed(name = "security_audit_time_idx") private Instant occurredAt;
    @Indexed(name = "security_audit_user_idx") private String username;
    private String method;
    private String path;
    private int status;
    private String remoteAddress;
    private long durationMillis;
    private String requestId;

    public SecurityAuditEvent() {}
    public SecurityAuditEvent(Instant occurredAt, String username, String method, String path, int status,
                              String remoteAddress, long durationMillis, String requestId) {
        this.occurredAt = occurredAt; this.username = username; this.method = method; this.path = path;
        this.status = status; this.remoteAddress = remoteAddress; this.durationMillis = durationMillis;
        this.requestId = requestId;
    }
    public String getId() { return id; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getUsername() { return username; }
    public String getMethod() { return method; }
    public String getPath() { return path; }
    public int getStatus() { return status; }
    public String getRemoteAddress() { return remoteAddress; }
    public long getDurationMillis() { return durationMillis; }
    public String getRequestId() { return requestId; }
}
