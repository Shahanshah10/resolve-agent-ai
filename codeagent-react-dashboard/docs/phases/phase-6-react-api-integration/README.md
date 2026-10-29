# Phase 6 — React dashboard API integration

> **Status: planned / partially covered.** This guide defines completion work; it is not evidence that every API-backed dashboard feature is implemented.

Phase 6 completes the React dashboard's integration with the existing Spring Boot APIs. Start from the shared [Phase 6 prompt](../../../../.github/prompts/phase-6-react-api-integration.prompt.md) and source-verified [API contract](../../API-CONTRACT.md).

## Existing foundation

The dashboard already has typed API modules, DTOs and mappers, live `/api/v1` calls, a session-scoped HTTP Basic credential flow, and basic error presentation. Do not reintroduce a demo adapter or invent routes.

Known gaps include complete background-job polling and end-to-end coverage of all supported lifecycle actions. Verify each claimed gap and each route in the current frontend and backend before implementing work.

## Scope and implementation order

1. Inventory each dashboard action and map it to a real backend route, method, request DTO, response DTO, and authorization rule.
2. Resolve mismatches in issue/repository pagination, proposal/approval data, validation jobs, and nullable fields.
3. Implement truthful loading, empty, retry, authentication, rate-limit, validation, and server-error states.
4. Add safe status polling for scan and validation jobs where the UI exposes them; use bounded polling with cancellation/backoff and stop at terminal states.
5. Keep approval tokens out of URLs, logs, local storage, and analytics. Maintain server-side reviewer/hash enforcement.
6. Add focused frontend and backend contract tests, then synchronize the API contract document.

## Acceptance criteria

- Every exposed UI action calls an implemented endpoint with the correct HTTP method, path, headers, and body.
- DTOs/mappers match backend responses, including pagination, optional values, and `202`/`204` responses.
- Missing backend, expired credentials, `401`, `403`, `429`, validation errors, and server errors are visible and recoverable without demo fallback.
- Queued jobs are represented accurately and polling is bounded, cancellable, and stopped when complete or failed.
- No dashboard behavior can bypass backend authorization, approval, patch-hash, or audit checks.
- Focused tests cover success and representative failure paths; docs reflect the actual contract.

## Validation gate

```bash
# Backend, when backend API behavior changes
(cd ../code-agent && ./mvnw --batch-mode --no-transfer-progress -Dtest=RelevantTest test)

# Dashboard (run from codeagent-react-dashboard/)
npm run build
npm run test:e2e
```

Run only checks relevant to the change; the E2E command requires a reachable backend and suitable test data. Follow [BUILD-RESULTS.md](BUILD-RESULTS.md) for recorded evidence and unverified criteria.
