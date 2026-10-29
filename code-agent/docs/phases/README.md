# Backend implementation phases

The root [README](../../README.md) is the single current backend guide, including setup, API examples, phase implementation summaries, and operational constraints. This page indexes historical phase evidence; the phase reports are snapshots and must not be interpreted as current validation unless explicitly dated.

| Phase | Scope | Build evidence |
|---|---|---|
| 2 — Repository discovery | Repository registration, GitHub webhooks, durable scan jobs, issue discovery and deduplication | [Build results](./phase-2-repository-discovery/BUILD-RESULTS.md) |
| 3 — Reviewer approval | Patch proposals, email notification, reviewer-bound expiring tokens, patch-hash-bound decisions | [Build results](./phase-3-reviewer-approval/BUILD-RESULTS.md) |
| 4 — Patch validation and delivery | Approved-patch checks, isolated validation, dedicated branch and pull-request creation | [Build results](./phase-4-patch-delivery/BUILD-RESULTS.md) |
| 5 — Security and deployment hardening | Authorization, rate limiting, audit events, MongoDB indexes, CI and container deployment controls | [Build results](./phase-5-security-hardening/BUILD-RESULTS.md) |

The React dashboard's phases 6–8 are documented in its [phase guide index](../../../codeagent-react-dashboard/README.md#react-phase-guides-and-build-results).

## Status interpretation

- Phase descriptions explain intended scope and are summarized in the root backend README.
- Build-results documents preserve what was actually observed at the time. Later checks do not retroactively convert earlier blocked checks into passes.
- Current backend unit-test and dashboard build/E2E results are listed in the Phase 5 report's dated follow-up section.
- A passing unit suite is not equivalent to a full clean verify, dependency scan, Docker deployment, GitHub write-flow test, or production-readiness approval.
