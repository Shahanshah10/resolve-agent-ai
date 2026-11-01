# CodeAgent AI API contract

This document describes routes currently implemented by the Spring controllers. The backend source is authoritative; this is not a proposed future API. All application routes use `/api/v1`.

The React dashboard's JSON DTOs and mappings are defined in [`src/api/types.ts`](../src/api/types.ts) and [`src/api/mappers.ts`](../src/api/mappers.ts). Backend request validation and response types are defined by the controller and DTO classes in [`../code-agent/src/main/java/com/shah/codeagent`](../../code-agent/src/main/java/com/shah/codeagent).

## Authentication

All listed application routes require HTTP Basic authentication except the signed GitHub webhook and public Actuator health/readiness/info endpoints. Configure CORS and authentication on the backend; the frontend sends the Basic `Authorization` header, uses `credentials: "include"`, and marks API calls with `X-Requested-With: XMLHttpRequest`. For this marker the backend returns `401` without `WWW-Authenticate`, preventing a native browser credential popup; other clients retain the normal Basic challenge. Dashboard credentials are session-scoped, not a production identity solution.

The examples use environment variables rather than credential literals:

```bash
API='http://localhost:8080'
AUTH="$CODE_AGENT_SECURITY_USERNAME:$CODE_AGENT_SECURITY_PASSWORD"
```

## Routes

| Method | Path | Purpose | Response |
|---|---|---|---|
| `GET` | `/api/v1/info` | Application information | JSON object |
| `GET` | `/api/v1/activity?page=0&size=50` | Paginated mutation/failure audit history; developer/reviewer/admin | Spring `Page<ActivityEventResponse>` |
| `GET` | `/api/v1/repositories` | List registered repositories | `RepositoryRegistration[]` |
| `POST` | `/api/v1/repositories` | Register a GitHub repository | `201`, `RepositoryRegistration` |
| `GET` | `/api/v1/repositories/{repositoryId}` | Read a repository | `RepositoryRegistration` |
| `DELETE` | `/api/v1/repositories/{repositoryId}` | Deactivate a repository | `204` |
| `POST` | `/api/v1/repositories/{repositoryId}/scans` | Queue a scan; optional `Idempotency-Key` header | `202`, `ScanJob` |
| `GET` | `/api/v1/scans/{jobId}` | Read scan-job status | `ScanJob` |
| `POST` | `/api/v1/repositories/{repositoryId}/discovery-reports` | Submit normalized trusted findings | `202`, accepted counts |
| `GET` | `/api/v1/issues` | List findings; optional `repositoryId`, `page`, `size` | Spring `Page<CodeIssue>` (size capped at 100) |
| `PUT` | `/api/v1/issues/reviews` | Submit 1–100 INCLUDE/EXCLUDE/DEFER decisions and comments; requires `Idempotency-Key` | Per-issue result list |
| `POST` | `/api/v1/issues/proposals` | Generate only for explicitly included, unlocked issues; requires `Idempotency-Key` | Per-issue generation result list (`207`) |
| `POST` | `/api/v1/issues/{issueId}/proposal` | Generate a proposal for a finding | `201`, `PatchProposalResponse` |
| `POST` | `/api/v1/issues/pull-requests` | Publish 1–100 individually approved patches as one repository PR; requires `Idempotency-Key` | `201`, managed PR lifecycle record |
| `GET` | `/api/v1/issues/pull-requests?repositoryId=...` | List repository PR lifecycle/history records | `RepositoryPullRequest[]` |
| `PUT` | `/api/v1/issues/pull-requests/{pullRequestId}/release` | Reviewer/admin releases locks for closed or failed unmerged PR records | Updated lifecycle record |
| `GET` | `/api/v1/issues/merged` | Page through issues archived after a verified merge | Spring `Page<CodeIssue>` |
| `GET` | `/api/v1/issues/{issueId}/review-history` | Read append-only review decision history | `IssueReviewAuditEvent[]` |
| `GET` | `/api/v1/patch-proposals` | List proposals | `PatchProposalResponse[]` |
| `GET` | `/api/v1/patch-proposals/{proposalId}/diff` | Read the exact patch diff and AI explanation | `PatchDiffResponse` |
| `POST` | `/api/v1/patch-proposals` | Create a generic proposal | `201`, `PatchProposalResponse` |
| `GET` | `/api/v1/approvals/{approvalId}` | Read the caller's approval request | `ApprovalResponse` |
| `POST` | `/api/v1/approvals/{approvalId}/decision` | Approve or reject with token and decision | `ApprovalResponse` |
| `POST` | `/api/v1/patch-proposals/{proposalId}/validate-and-publish` | Queue validation/publication for an approved proposal | `ValidationJobResponse` |
| `GET` | `/api/v1/patch-validation-jobs/{jobId}` | Read validation/publication status | `ValidationJobResponse` |
| `POST` | `/api/v1/webhooks/github` | Accept a signed GitHub webhook | Event response |

Actuator endpoints are configured separately: `GET /actuator/health`, `/actuator/health/liveness`, and `/actuator/health/readiness`.

There is no standalone dashboard summary route. The dashboard derives its summary from repository, paginated issue, and proposal data. There are also no `/api/v1/patches/{id}/validate` or `/api/v1/approvals/{patchId}/decision` routes; use the paths in this table.

Activity responses include the actor, method, path (without query parameters), HTTP status, duration, correlation ID, and timestamp. Remote addresses, request bodies, authorization headers, approval tokens, and patch contents are not returned. The endpoint exposes only persisted security-audit records; it does not fabricate business events.

## Common request examples

Register a repository:

```bash
curl --fail-with-body -u "$AUTH" \
  -H 'Content-Type: application/json' \
  -X POST "$API/api/v1/repositories" \
  -d '{"url":"https://github.com/OWNER/REPOSITORY","active":true}'
```

Queue a scan:

```bash
curl --fail-with-body -u "$AUTH" \
  -H 'Idempotency-Key: manual-scan-unique-key' \
  -X POST "$API/api/v1/repositories/REPOSITORY_ID/scans"
```

List issues:

```bash
curl --fail-with-body -u "$AUTH" \
  "$API/api/v1/issues?repositoryId=REPOSITORY_ID&page=0&size=50"
```

Create a proposal from an issue:

```bash
curl --fail-with-body -u "$AUTH" \
  -X POST "$API/api/v1/issues/ISSUE_ID/proposal"
```

Decide an approval. Keep the token in the request body, never in the URL:

```bash
curl --fail-with-body -u "$AUTH" \
  -H 'Content-Type: application/json' \
  -X POST "$API/api/v1/approvals/APPROVAL_ID/decision" \
  -d '{"token":"TOKEN_FROM_REVIEW_EMAIL","decision":"APPROVE","comment":"Reviewed"}'
```

Queue validation and pull-request publication only after approval:

```bash
curl --fail-with-body -u "$AUTH" \
  -X POST "$API/api/v1/patch-proposals/PROPOSAL_ID/validate-and-publish"
```

## Important workflow constraints

- Proposal creation does not approve or apply the patch.
- Newly discovered issues default to `EXCLUDE`; reviewers can select issues and submit batched INCLUDE or EXCLUDE decisions. Including issues opens a confirmation dialog with an optional comment. Patch generation remains server-gated to active, unlocked issues explicitly stored as `INCLUDE`. When a proposal is generated, the stored include comment is included in the approval email sent to configured reviewers.
- A batch patch-generation request sends one aggregated approval email per configured reviewer for the newly generated proposals in that request. Each proposal retains its own approval request, one-time token, and individual decision.
- Issue-linked proposals require a persisted `INCLUDE` review decision. Excluded and deferred issues cannot be sent to AI generation or PR execution.
- Approval is tied to the exact patch hash and authenticated reviewer.
- A repository PR requires every selected patch to be individually approved, hash-verified, non-overlapping, and associated with an included, unlocked issue. The server locks issues before executing the PR pipeline.
- The Approvals and Patch review pages show one PR action per repository when issue-linked patches are approved. The action submits all currently eligible approved proposal IDs for that repository in one request; the server remains authoritative and caps each PR at 100 patches.
- Managed pull requests are one per repository request. Signed `pull_request` webhooks update lifecycle state; closing without merge leaves issues locked, while a confirmed merge archives only associated issues. Reviewers/admins may explicitly release closed or failed PR locks.
- Validation runs before a PR is created and records pass/fail/timeout results. The pipeline creates a dedicated branch and pull request; it does not merge or deploy.
- A submitted discovery report is stored as data; submitted commands and code are never executed by that endpoint.
