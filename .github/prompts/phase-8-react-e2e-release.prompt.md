---
description: "Validate the React dashboard end to end against the real Spring API, production build, configuration, and release checklist"
name: "ResolveAgent AI — Phase 8 React E2E and Release"
argument-hint: "Specify the end-to-end journey, environment, and release checks"
agent: "agent"
---

# Phase 8 — React end-to-end validation and release readiness

Validate a requested end-to-end dashboard journey and frontend release candidate. Build and passing browser tests are evidence for those checks only; they do not prove full production readiness.

## Procedure

1. Read the root [workspace instructions](../copilot-instructions.md), [master prompt](./master.prompt.md), dashboard [README](../../codeagent-react-dashboard/README.md), and [API contract](../../codeagent-react-dashboard/docs/API-CONTRACT.md).
2. Inspect Playwright configuration, existing `e2e/` specs, npm scripts, frontend environment variables, backend controllers/security, and the required test data before running commands.
3. Check backend/frontend readiness and authentication without printing credentials. Reuse an existing server when safe; do not replace or terminate user-owned services without explicit permission.
4. Define the exact journey and evidence. Prefer isolated disposable test fixtures or mocked API boundaries. For a live backend, default to non-mutating reads. Before connecting/deactivating repositories, enqueueing scans, creating proposals, making approval decisions, or publishing a PR, verify the target is disposable and obtain explicit authorization when it is not.
5. Test the end-to-end observable workflow with accessible locators and deterministic assertions. Cover relevant success, empty, unauthenticated/forbidden, validation, network/server error, rate-limit, retry, and queued-job states. Do not use arbitrary waits or rely only on a successful page load.
6. Run `npm run build` and the focused E2E specs; run the full E2E suite when the environment and test data are stable. Run backend checks when backend behavior is part of the claimed journey.
7. Review production configuration: API base URL, HTTPS/TLS expectations, CORS, credential handling, secret injection, build output, static hosting/routing, and failure monitoring. Never put secrets in Vite variables intended for browser delivery.
8. Update the frontend README/API contract and dated validation report with actual results. Separate UI, mocked API contract, live Spring/MongoDB, GitHub, sandbox, and production-deployment evidence.

## Safety and release gate

- Never approve, validate/publish, merge, or deploy a real patch to test the UI.
- Avoid shared-state mutations and ensure cleanup of any explicitly authorized disposable fixtures.
- The backend uses a local single-user HTTP Basic bootstrap; it is not production identity management.
- Production Compose intentionally does not mount the Docker socket, while the current validation runner invokes Docker locally. Do not call patch validation production-ready or mount the host socket to make a smoke test pass.
- Report Docker-dependent and external-provider checks as blocked/skipped when unavailable.
- A release-ready claim requires the user's release criteria and evidence for frontend build/tests, deployed app behavior, security/identity setup, runner architecture, and rollback/operational controls; otherwise report only the verified scope and remaining blockers.

## Acceptance checklist

- The requested journey is exercised with deterministic observable assertions and safe test data.
- Frontend build and focused browser tests pass, or failures/blocked checks are clearly reported.
- Actual API interaction is distinguished from mocked contract tests.
- No real approval, PR publication, merge, deployment, or shared-data mutation occurred without authorization.
- Environment/configuration and remaining release blockers are documented accurately.
