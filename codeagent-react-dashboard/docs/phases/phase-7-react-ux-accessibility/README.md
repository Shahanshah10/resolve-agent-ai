# Phase 7 — React UX, accessibility, and responsive behavior

> **Status: planned / partially covered.** Existing dashboard pages are not proof that all journeys or accessibility criteria below are complete.

Phase 7 completes the end-user experience across the React dashboard. Start from the shared [Phase 7 prompt](../../../../.github/prompts/phase-7-react-ux-accessibility.prompt.md) and preserve the verified contracts from [Phase 6](../phase-6-react-api-integration/README.md).

## Scope and implementation order

1. Inventory navigation, pages, key user journeys, and each action's backend-supported state transitions.
2. Improve consistency across overview, repositories, issues, patch review, approvals, audit, and settings screens without inventing unsupported actions.
3. Complete responsive behavior for narrow and wide layouts.
4. Ensure semantic headings, labels, accessible names, keyboard navigation, visible focus, dialog behavior, and announcements for asynchronous status changes.
5. Distinguish initial loading, refresh, empty data, no search matches, request error, retry, queued/running/completed/failed status, and successful server-confirmed actions.
6. Prevent duplicate in-flight submissions, but do not show local success before server confirmation.
7. Add focused browser coverage using accessible roles/names and isolated data; avoid arbitrary sleeps, brittle selectors, and mutations to shared live data.

## Acceptance criteria

- All changed journeys are operable by keyboard and expose meaningful names, roles, labels, and status messages.
- Layout remains functional at desktop and mobile viewport sizes.
- Loading, empty, no-match, error, retry, busy, and success states are visually and semantically distinguishable where applicable.
- Controls only advertise behavior supported by the current API.
- Approval and validation status reflect server responses; no local action bypasses reviewer approval or patch-integrity rules.
- Focused Playwright checks verify changed user-visible behavior and the production TypeScript/Vite build succeeds.

## Validation gate

```bash
npm run build
npm run test:e2e
```

Use the browser validation procedure in the shared [runtime-validation skill](../../../../.github/skills/runtime-validation/SKILL.md). Follow [BUILD-RESULTS.md](BUILD-RESULTS.md) for baseline results and unmet criteria.
