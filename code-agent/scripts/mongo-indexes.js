// Run against the application database with mongosh after authenticating as a DB administrator.
// Set MONGO_APP_DATABASE in the shell environment or change the fallback deliberately.
const databaseName = process.env.MONGO_APP_DATABASE || "code_agent";
const appDb = db.getSiblingDB(databaseName);

appDb.repository_registrations.createIndex({canonicalUrl: 1}, {unique: true, name: "canonical_url_unique"});
appDb.scan_jobs.createIndex({repositoryId: 1, idempotencyKey: 1}, {unique: true, name: "scan_idempotency_unique"});
appDb.scan_jobs.createIndex({status: 1, retryAfter: 1, createdAt: 1}, {name: "scan_job_pending_idx"});
appDb.scan_jobs.createIndex({status: 1, lockedUntil: 1}, {name: "scan_job_expired_lease_idx"});
appDb.repository_scans.createIndex({repositoryId: 1}, {name: "repository_scans_repository_idx"});
appDb.code_issues.createIndex(
    {repositoryId: 1, sourceRevision: 1, filePath: 1, ruleId: 1, fingerprint: 1},
    {unique: true, name: "issue_dedupe_unique"}
);
appDb.webhook_deliveries.createIndex({deliveryId: 1}, {unique: true, name: "delivery_id_unique"});
appDb.patch_proposals.createIndex({repositoryId: 1}, {name: "patch_proposals_repository_idx"});
appDb.patch_proposals.createIndex({patchHash: 1}, {name: "patch_proposals_hash_idx"});
appDb.approval_requests.createIndex({proposalId: 1, reviewerUsername: 1}, {
    unique: true,
    name: "proposal_reviewer_unique"
});
appDb.approval_requests.createIndex({expiresAt: 1}, {name: "approval_expiry_idx"});
appDb.approval_audit_events.createIndex({approvalRequestId: 1}, {unique: true, name: "approval_audit_once_unique"});
appDb.patch_validation_jobs.createIndex({proposalId: 1}, {name: "patch_jobs_proposal_idx"});
appDb.patch_validation_jobs.createIndex({status: 1}, {name: "patch_jobs_status_idx"});
appDb.patch_audit_events.createIndex({jobId: 1}, {name: "patch_audit_job_idx"});
appDb.patch_audit_events.createIndex({occurredAt: 1}, {name: "patch_audit_time_idx"});
appDb.security_audit_events.createIndex({occurredAt: 1}, {name: "security_audit_time_idx"});
appDb.security_audit_events.createIndex({username: 1}, {name: "security_audit_user_idx"});

print(`Indexes ensured for ${databaseName}`);
