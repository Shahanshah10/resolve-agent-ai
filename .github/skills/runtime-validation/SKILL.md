---
name: runtime-validation
description: "Use when asked to run or verify the ResolveAgent AI backend, React dashboard, live APIs, browser journeys, or deployment readiness and report observed runtime evidence."
argument-hint: "Specify the application, runtime journey, and required evidence"
---

# ResolveAgent AI runtime validation

Use this workflow for an evidence-based runtime check, not as a substitute for unit tests or a production security review.

## Procedure

1. Read the root [workspace instructions](../../copilot-instructions.md), backend [deployment guidance](../../../code-agent/README.md#phase-5-security-and-deployment-hardening), and dashboard [README](../../../codeagent-react-dashboard/README.md).
2. Identify required services and test data before running anything. Check whether backend/frontend servers are already running and avoid replacing or stopping a user-owned process without explicit authorization.
3. Probe readiness with the documented health endpoint. Check frontend configuration (`VITE_API_BASE_URL`) and authentication approach without printing passwords/tokens.
4. Prefer non-mutating API probes. Before a state-changing call (register/deactivate repository, enqueue scan, create proposal, decide approval, validate/publish), verify the target is disposable or get explicit user authorization. Never approve, publish, merge, or deploy just to smoke-test.
5. For browser flows, use the existing Playwright setup and stable accessibility locators. Do not create/delete records in a shared live database unless a dedicated fixture and cleanup strategy are established.
6. Run relevant backend/frontend checks and record exact output/status. Label Docker-dependent checks blocked when Docker is unavailable; do not claim that a live API 200 proves full workflow correctness.
7. Summarize tested layers, safe observations, skipped/destructive paths, infra limitations, and actionable next steps.

## Runtime limitations to report accurately

- The backend uses a local single-user HTTP Basic bootstrap; it is not production identity management.
- The production Compose setup intentionally does not expose the Docker socket although the current validation runner invokes Docker locally.
- Scan and validation actions may be rate-limited or mutate external GitHub/MongoDB state.
- Browser UI behavior, backend route behavior, Mongo persistence, Docker sandbox execution, and production readiness are separate validation claims.
