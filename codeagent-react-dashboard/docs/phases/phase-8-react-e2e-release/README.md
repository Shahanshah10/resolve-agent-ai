# Phase 8 — React end-to-end validation and release readiness

> **Status: planned / partially covered.** A passing dashboard build or existing browser tests alone do not establish end-to-end completion or production readiness.

Phase 8 verifies the integrated React-to-Spring user journeys and prepares evidence for a release decision. Start from the shared [Phase 8 prompt](../../../../.github/prompts/phase-8-react-e2e-release.prompt.md), [Phase 6 API integration](../phase-6-react-api-integration/README.md), and [Phase 7 UX/accessibility](../phase-7-react-ux-accessibility/README.md).

## Scope and implementation order

1. Define deterministic E2E journeys and isolated test-data setup/cleanup. Do not use shared production-like data for destructive flows.
2. Verify browser-to-backend authentication, CORS, error responses, pagination, and actual API calls—not only page rendering.
3. Cover safe repository/issue browsing, proposal display, approval UI behavior using controlled fixtures, validation-job status, and failure handling.
4. Never approve a real proposal, publish a PR, merge, or deploy as a smoke test. Use isolated fixtures or mocked API boundaries for state-changing flows.
5. Validate environment configuration, HTTPS expectations, CORS, session credential handling, static hosting/routing, and browser-visible secret exposure.
6. Run frontend build, focused/full browser tests, and backend checks required by the changed integration. Record exactly what ran.
7. Evaluate deployment blockers, monitoring, rollback, and operational requirements separately; document unverified external services and Docker-dependent tests.

## Acceptance criteria

- E2E tests assert observable results across the intended UI/API boundary with deterministic, safe data.
- Success, empty, authentication/authorization, validation, network/server, rate-limit, and job-terminal states are covered where applicable.
- No test mutates shared repository/approval/GitHub data without explicit authorization and reliable cleanup.
- Frontend build and relevant tests pass, or failures and unavailable infrastructure are recorded transparently.
- Documentation separates mocked API evidence, live Spring/MongoDB evidence, GitHub evidence, Docker sandbox evidence, and production deployment evidence.
- Production readiness is not claimed while single-user HTTP Basic identity or the sandbox/socket deployment mismatch remains unresolved.

## Validation gate

```bash
# Run from codeagent-react-dashboard/
npm run build
npm run test:e2e

(cd ../code-agent && ./mvnw --batch-mode --no-transfer-progress test)
```

Only run live state-changing operations against an approved disposable environment. Follow [BUILD-RESULTS.md](BUILD-RESULTS.md) for observed checks and remaining release gates.
