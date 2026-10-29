---
description: "Complete or extend React dashboard integration with the existing Spring Boot APIs, typed models, authentication, and error handling"
name: "ResolveAgent AI — Phase 6 React API Integration"
argument-hint: "Name the dashboard feature and backend API behavior to integrate"
agent: "agent"
---

# Phase 6 — React dashboard and live API integration

Implement a requested dashboard feature using the real Spring Boot API. The dashboard already has typed API modules, mappers, live `/api/v1` calls, session-scoped Basic-auth credentials, and no demo adapter. Inspect the current frontend and backend before changing either.

## Procedure

1. Read the root [workspace instructions](../copilot-instructions.md), [master prompt](./master.prompt.md), dashboard [README](../../codeagent-react-dashboard/README.md), and [API contract](../../codeagent-react-dashboard/docs/API-CONTRACT.md).
2. Trace the relevant user action through the React page/component, API facade, endpoint module, DTO type, mapper, Spring controller/request/response types, service, and authorization.
3. Confirm the live route and JSON shape from backend source. Do not invent endpoints such as a dashboard summary endpoint, silently adapt to stale contracts, or assume API calls succeed.
4. Implement the feature with typed request/response data and explicit UI behavior for loading, empty, success, and failure states. Keep secrets out of source; use the existing session credential flow. Do not add demo data or success-shaped fallbacks.
5. Preserve backend authorization and approval rules. The frontend is not a security boundary; never approve, apply, merge, or deploy locally. Approval tokens must not appear in URLs, persistent browser storage, logs, or analytics.
6. Handle pagination, nullable/optional fields, `202 Accepted` job responses, `204 No Content`, authentication errors, rate limits, and backend problem responses according to the actual API contract.
7. Add or update focused tests. Keep browser/API tests isolated and avoid mutating shared live repositories, approval decisions, or GitHub resources.
8. Update backend/frontend API docs when the public contract changes. Run `npm run build` and the narrowest applicable tests; use backend tests when server behavior changes. Report exact commands and evidence.

## Acceptance checklist

- Every UI action reaches the intended implemented endpoint and uses its actual method/path/body.
- DTOs and mapper behavior match backend responses, including optional and paginated values.
- Missing backend, expired credentials, `401/403`, `429`, validation errors, and server failures are visible and recoverable.
- No placeholder/demo behavior, hardcoded credentials, invented routes, or automatic security decisions remain.
- Changed API contracts are documented and tested on both sides when applicable.
