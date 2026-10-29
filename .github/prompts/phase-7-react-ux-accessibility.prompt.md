---
description: "Finish React dashboard user journeys, responsive behavior, accessibility, loading, empty, error, and action feedback states"
name: "ResolveAgent AI — Phase 7 React UX"
argument-hint: "Name the screen or user journey and its UX acceptance criteria"
agent: "agent"
---

# Phase 7 — React dashboard UX and interaction completeness

Improve the requested dashboard screen or journey without changing backend security policy or inventing product behavior. Inspect existing pages, shared components, styles, API state handling, and Playwright coverage first.

## Procedure

1. Read the root [workspace instructions](../copilot-instructions.md), [master prompt](./master.prompt.md), dashboard [README](../../codeagent-react-dashboard/README.md), and the relevant React files.
2. Define the existing user journey and observable acceptance criteria. Confirm workflow semantics from the backend/API contract; ask before making ambiguous approval, retry, cancellation, or destructive-action decisions.
3. Implement within existing component/style patterns. Preserve visual consistency while ensuring usable narrow-screen layouts, keyboard operation, visible focus, semantic headings/labels, accessible dialogs, and clear status announcements.
4. Cover asynchronous states explicitly: initial loading, refresh, empty data, no search matches, request failure, retry, queued/running/completed/failed jobs, and disabled/busy actions where those states are supported by the backend.
5. Keep controls truthful: show only actions the current backend supports; do not make a decorative button look functional. Do not locally mark an approval as complete until the server confirms the decision. Never apply, merge, or deploy patches from the dashboard.
6. Use stable accessible names and roles. Avoid arbitrary sleeps and brittle CSS selectors in browser tests. Do not make screenshots or copy any proprietary product artwork; existing assets must retain their licensing/attribution requirements.
7. Add focused component or browser coverage for the changed journey. Prefer isolated API fixtures over shared live user data. Update dashboard docs if a capability or limitation changes.
8. Run `npm run build` and targeted tests. When visual/browser interaction changes materially, run the focused Playwright spec and report any browser/environment limitations.

## Acceptance checklist

- Keyboard and assistive-technology users can identify, reach, operate, and understand the changed controls.
- Layout remains functional at desktop and mobile viewport widths.
- Loading, empty, no-match, error, retry, and success states are distinguishable and actionable.
- Busy controls prevent duplicate actions without trapping the user.
- Displayed state is based on server responses, not fabricated local success.
- Tests cover the requested observable journey without unsafe changes to shared data.
