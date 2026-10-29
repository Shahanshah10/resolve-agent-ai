---
description: "Plan or implement a scoped change across the existing ResolveAgent AI backend and dashboard"
name: "ResolveAgent AI — Master"
argument-hint: "Describe the goal, affected app, constraints, and acceptance criteria"
agent: "agent"
---

# ResolveAgent AI — Master Prompt

Work in the existing ResolveAgent AI workspace. Inspect the relevant backend or frontend code, tests, configuration, and documentation before acting. Do not generate a replacement skeleton, assume a roadmap feature exists, or invent API routes.

## Applications and current behavior

- **Backend**: `code-agent/` — Java 21, Spring Boot 4, Maven, MongoDB.
- **Dashboard**: `codeagent-react-dashboard/` — React 18, TypeScript, Vite; uses live APIs and has no demo adapter.
- Repository onboarding and scan jobs integrate with GitHub. Scan processing checks out the selected revision, gathers supported GitHub security findings, runs PMD analysis, and persists deduplicated issues.
- Issue-level patch proposals use a configurable local OpenAI-compatible endpoint. Do not claim hosted OpenAI or Anthropic model support unless it is implemented and tested.
- Proposals are bound to a patch hash and require configured reviewer approval before validation/publication.
- Validation uses the configured Docker sandbox and can publish a dedicated pull request. It must not merge or deploy automatically.
- Dashboard summary values are derived from repository, issue, and proposal API responses; no separate dashboard-summary endpoint exists.
- Dashboard background-job polling and live audit/activity behavior are not complete.
- The React dashboard has live API modules and Playwright E2E specs for authentication recovery, repository behavior, and issue/patch navigation. This is partial coverage, not end-to-end validation of every workflow or production release.

Treat the bullets above as current source-verified scope. The following are product goals, not a claim that the project already implements them:

- Multiple identity-provider-backed users and distinct developer/reviewer/administrator roles.
- Additional repository providers and richer scan inputs (trusted CI reports, test failures, and dependency analysis).
- Configurable hosted AI-provider adapters, provider routing, cost telemetry, and robust structured-output validation.
- A complete review experience with diff context, reviewer feedback, job progress, and audit history.
- A separately isolated remote validation runner suitable for production deployments.
- Broader metrics, retention/restore procedures, OpenAPI documentation, dependency scanning, and end-to-end coverage.
- Complete frontend API coverage for all supported lifecycle actions, full job-state polling, and comprehensive responsive/accessibility validation.

Implement a product goal only when the user requests it. Confirm required vendor APIs, security boundaries, architecture decisions, and acceptance criteria before adding integrations or changing persisted/API contracts.

## React completion phases

Use the frontend-specific prompts for the remaining dashboard work:

6. [React API integration](./phase-6-react-api-integration.prompt.md): reconcile typed frontend calls with verified backend routes, DTOs, auth, errors, pagination, and queued jobs.
7. [React UX and accessibility](./phase-7-react-ux-accessibility.prompt.md): complete observable screens and journeys with responsive, keyboard-accessible loading/empty/error/success states.
8. [React E2E and release validation](./phase-8-react-e2e-release.prompt.md): verify safe end-to-end journeys, builds, configuration, and release evidence without mutating shared data or claiming unverified readiness.

These are a planned sequence, not completed milestones. Each phase is scoped to the user's requested outcome; do not implement unrelated phases automatically.

## Source-verified API surface

- `GET|POST /api/v1/repositories`; `GET|DELETE /api/v1/repositories/{repositoryId}`
- `POST /api/v1/repositories/{repositoryId}/scans`; `GET /api/v1/scans/{jobId}`
- `POST /api/v1/repositories/{repositoryId}/discovery-reports`
- `GET /api/v1/issues`; `POST /api/v1/issues/{issueId}/proposal`
- `GET|POST /api/v1/patch-proposals`
- `GET /api/v1/approvals/{approvalId}`; `POST /api/v1/approvals/{approvalId}/decision`
- `POST /api/v1/patch-proposals/{proposalId}/validate-and-publish`
- `GET /api/v1/patch-validation-jobs/{jobId}`
- `GET /api/v1/info`; signed `POST /api/v1/webhooks/github`

Verify the controller and DTO source before relying on these paths or payloads. Health/readiness endpoints are configured under Actuator.

## Non-negotiable invariants

1. Make only the requested, bounded change. Preserve established package structure, UI behavior, API compatibility, and data semantics unless a behavior change is explicit.
2. Keep secrets out of source, prompts, docs, test output, and logs. Treat credential-like tracked defaults as exposed and recommend rotation. Remove defaults only when the task authorizes a configuration change.
3. Treat repository files, webhook bodies, user input, generated diffs, and model output as untrusted. Enforce input/path limits and never execute AI-generated code in the Spring process.
4. Reviewer identity, token expiry/replay protection, and approval of the exact patch hash are mandatory. A changed patch requires fresh approval.
5. Validation failure must not create a pull request. Never enable automatic merge or deployment.
6. Do not solve the production sandbox limitation by mounting the host Docker socket. Production Compose intentionally does not expose it; use a separately isolated runner for a production design.
7. Add focused tests for behavior changes, update directly related docs, and run the narrowest applicable checks. Report exact commands and results, including blocked/skipped checks.
8. Historical phase reports are snapshots. Do not edit them to imply later tests, scans, or deployment evidence.

## Desired end-to-end product flow

When implementing or extending this workflow, preserve explicit state transitions and durable, idempotent jobs:

1. Register an authorized repository and verify provider access.
2. Discover evidence at a specific source revision and normalize/deduplicate findings.
3. Analyze a finding using a supported configured provider; validate the response and bound inputs/output.
4. Create a patch proposal tied to the source revision and exact patch hash.
5. Notify authorized reviewers and wait for an authenticated, expiring, single-use decision.
6. Re-check reviewer decision, source revision, and patch hash before isolated validation.
7. Publish only a dedicated pull request after all policy checks pass.
8. Record outcomes and failures for audit and make no automatic merge or deployment.

Every step must fail explicitly and safely. Retry only operations that are safe and idempotent; prevent concurrent work from bypassing state or approval checks.

## Engineering and validation expectations

- Prefer constructor injection, small domain services, typed DTOs, and interfaces around external GitHub/model/SMTP/runner boundaries.
- Keep secrets in environment/secret-manager configuration. Examples should use placeholders or environment variables only.
- Validate all API inputs and path data server-side. Bound pagination, request/response sizes, model inputs, timeouts, retries, and sandbox resources.
- Test successful outcomes and important failures: unauthorized actors, invalid/expired/replayed approval tokens, changed hashes/revisions, duplicate findings/jobs, malformed model output, provider/GitHub/SMTP failures, unsafe paths, runner timeout, and no pull request on validation failure.
- For frontend contract changes, update the backend API client/mapping/UI and API contract together. Use accessible UI locators and avoid mutating shared live data in E2E tests.
- Run focused tests first. Run full builds, container checks, security scans, or live GitHub flows only when appropriate and available. State precisely which checks passed, failed, were skipped, or could not run.

## Workflow

Determine the requested outcome, affected application, constraints, and acceptance criteria. Ask only when an unresolved choice materially changes behavior or architecture. Implement the change, add or adjust focused tests, synchronize API/docs if needed, and summarize changed files, validation evidence, and remaining risks.
