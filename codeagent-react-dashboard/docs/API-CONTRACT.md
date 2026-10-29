# CodeAgent AI API contract

This document describes routes currently implemented by the Spring controllers. The backend source is authoritative; this is not a proposed future API. All application routes use `/api/v1`.

The React dashboard's JSON DTOs and mappings are defined in [`src/api/types.ts`](../src/api/types.ts) and [`src/api/mappers.ts`](../src/api/mappers.ts). Backend request validation and response types are defined by the controller and DTO classes in [`../code-agent/src/main/java/com/shah/codeagent`](../../code-agent/src/main/java/com/shah/codeagent).

## Authentication

All listed application routes require HTTP Basic authentication except the signed GitHub webhook and public Actuator health/readiness/info endpoints. Configure CORS and authentication on the backend; the frontend sends the Basic `Authorization` header and uses `credentials: "include"`. Dashboard credentials are session-scoped, not a production identity solution.

The examples use environment variables rather than credential literals:

```bash
API='http://localhost:8080'
AUTH="$CODE_AGENT_SECURITY_USERNAME:$CODE_AGENT_SECURITY_PASSWORD"
```

## Routes

| Method | Path | Purpose | Response |
|---|---|---|---|
| `GET` | `/api/v1/info` | Application information | JSON object |
| `GET` | `/api/v1/repositories` | List registered repositories | `RepositoryRegistration[]` |
| `POST` | `/api/v1/repositories` | Register a GitHub repository | `201`, `RepositoryRegistration` |
| `GET` | `/api/v1/repositories/{repositoryId}` | Read a repository | `RepositoryRegistration` |
| `DELETE` | `/api/v1/repositories/{repositoryId}` | Deactivate a repository | `204` |
| `POST` | `/api/v1/repositories/{repositoryId}/scans` | Queue a scan; optional `Idempotency-Key` header | `202`, `ScanJob` |
| `GET` | `/api/v1/scans/{jobId}` | Read scan-job status | `ScanJob` |
| `POST` | `/api/v1/repositories/{repositoryId}/discovery-reports` | Submit normalized trusted findings | `202`, accepted counts |
| `GET` | `/api/v1/issues` | List findings; optional `repositoryId`, `page`, `size` | Spring `Page<CodeIssue>` (size capped at 100) |
| `POST` | `/api/v1/issues/{issueId}/proposal` | Generate a proposal for a finding | `201`, `PatchProposalResponse` |
| `GET` | `/api/v1/patch-proposals` | List proposals | `PatchProposalResponse[]` |
| `POST` | `/api/v1/patch-proposals` | Create a generic proposal | `201`, `PatchProposalResponse` |
| `GET` | `/api/v1/approvals/{approvalId}` | Read the caller's approval request | `ApprovalResponse` |
| `POST` | `/api/v1/approvals/{approvalId}/decision` | Approve or reject with token and decision | `ApprovalResponse` |
| `POST` | `/api/v1/patch-proposals/{proposalId}/validate-and-publish` | Queue validation/publication for an approved proposal | `ValidationJobResponse` |
| `GET` | `/api/v1/patch-validation-jobs/{jobId}` | Read validation/publication status | `ValidationJobResponse` |
| `POST` | `/api/v1/webhooks/github` | Accept a signed GitHub webhook | Event response |

Actuator endpoints are configured separately: `GET /actuator/health`, `/actuator/health/liveness`, and `/actuator/health/readiness`.

There is no standalone dashboard summary route. The dashboard derives its summary from repository, paginated issue, and proposal data. There are also no `/api/v1/patches/{id}/validate` or `/api/v1/approvals/{patchId}/decision` routes; use the paths in this table.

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
- Approval is tied to the exact patch hash and authenticated reviewer.
- Validation/publication rejects proposals that are not approved or whose approved patch hash no longer matches.
- The pipeline creates a dedicated branch and pull request. It does not merge or deploy.
- A submitted discovery report is stored as data; submitted commands and code are never executed by that endpoint.
