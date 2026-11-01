package com.shah.codeagent.scan;

public interface ScanJobClaimRepository {
    ScanJob claimNext(String workerId, java.time.Instant now, java.time.Instant leaseUntil);
}
