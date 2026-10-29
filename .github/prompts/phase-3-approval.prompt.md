---
description: "Change reviewer notification or approval behavior without weakening identity, expiry, replay, or patch-hash controls"
name: "ResolveAgent AI — Reviewer Approval"
argument-hint: "Describe the approval change and acceptance criteria"
agent: "agent"
---

Inspect the approval domain, token generation/storage, reviewer configuration, email delivery, controller authorization, and tests first. The approval workflow already exists; do not duplicate it or weaken it for convenience.

Preserve all of these invariants:
- The decision is authorized for the authenticated reviewer.
- Tokens are cryptographically secure, expiring, single-use, and not stored or logged in plaintext.
- Tokens are submitted in the request body, never placed in URLs.
- Approval is bound to the exact patch hash; any patch change requires fresh approval.
- Concurrent/retried decisions retain the established atomicity and idempotency semantics and create auditable outcomes.
- Approval does not execute, merge, or deploy a patch.

Implement only the requested change. Add focused JUnit tests for authorization, expiry, replay, idempotency, changed hashes, and notification failure where relevant. Update approval API docs and report actual validation results.
