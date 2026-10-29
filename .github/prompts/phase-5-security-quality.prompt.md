---
description: "Assess or harden ResolveAgent AI security, testing, dependency, and deployment controls"
name: "ResolveAgent AI — Security and Quality"
argument-hint: "Name the risk, assurance requirement, or deployment target"
agent: "agent"
---

Inspect current source, CI, security policy, and deployment files before changing controls. Verify existing authorization, rate limiting, audit events, MongoDB indexes, static-analysis config, and deployment boundaries rather than duplicating them or calling them production-ready.

The single-user HTTP Basic identity bootstrap and the mismatch between the Docker CLI sandbox and socket-free production Compose are known production blockers. Do not expose the service publicly or solve sandboxing by mounting the host Docker socket.

Never copy or repeat credentials, tokens, private source, or secret values. Treat credential-like defaults in tracked config as exposed. Rotate them and remove insecure fallbacks in an explicitly authorized configuration change.

Add regression tests for changed security behavior. Run available tests and scanners; distinguish completed, blocked, skipped, and unavailable checks. Update security/deployment docs with dates and actual evidence. Never claim a clean CVE scan or production readiness without corresponding verification.
