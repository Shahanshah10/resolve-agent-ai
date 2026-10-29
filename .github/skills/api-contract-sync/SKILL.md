---
name: api-contract-sync
description: "Use when adding, changing, or troubleshooting an API consumed by both CodeAgent AI Spring Boot and React dashboard, including routes, DTOs, authentication, mappings, and API docs."
argument-hint: "Name the API behavior and the backend/frontend acceptance criteria"
---

# API contract synchronization

Use this multi-step workflow whenever a change crosses the Spring backend and React dashboard.

## Procedure

1. Read the root [workspace instructions](../../copilot-instructions.md), [backend README](../../../code-agent/README.md), and [API contract](../../../codeagent-react-dashboard/docs/API-CONTRACT.md).
2. Verify the current controller mapping, request validation, response DTO/entity shape, security/CORS behavior, and service semantics. The implementation is authoritative; do not treat an old prompt or doc as a live contract.
3. Find the corresponding frontend API module, backend type, mapper, and UI consumer. Check how errors and `204`, pagination, nullable fields, and queued-job responses are handled.
4. Make the smallest compatible change. Update backend and frontend together when the public contract changes. Do not invent a dashboard endpoint or preserve a stale route solely because it appears in old docs.
5. Add focused backend tests for route/request/response behavior and frontend tests or browser coverage for the user-visible contract. Avoid browser tests that mutate shared live data unless the fixture is safely isolated.
6. Update the API contract table and examples to match the final controller and DTO implementation. Check all relative Markdown links.
7. Validate with the smallest relevant Maven test and frontend `npm run build`; run E2E only when the changed behavior warrants it and the required backend is available.
8. Report which layers were changed, actual routes and payload fields, exact checks run, and any unavailable integration services.

## Security checks

- Never put approval tokens or credentials in URLs.
- Keep authorization decisions server-side; the dashboard is not an enforcement boundary.
- Validate all client-provided IDs, filters, bodies, and paths server-side.
- Do not treat successful frontend compilation as proof that the backend route responds correctly.
