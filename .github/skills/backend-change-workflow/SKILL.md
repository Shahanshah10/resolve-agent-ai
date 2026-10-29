---
name: backend-change-workflow
description: "Use when implementing, debugging, testing, or documenting Java/Spring Boot backend changes in CodeAgent AI, including MongoDB, GitHub, approval, validation, and configuration work."
argument-hint: "Describe the backend change and acceptance criteria"
---

# Backend change workflow

Use this repeatable workflow for backend implementation tasks. For a single focused task without multi-step execution, the matching workspace prompt may be sufficient.

## Procedure

1. Read the root [workspace instructions](../../copilot-instructions.md), [backend README](../../../code-agent/README.md), and the relevant phase/security docs.
2. Trace the implementation from controller/request DTO through service/domain/repository/integration boundary. Inspect existing focused tests and check the actual route/config names before editing.
3. State the bounded behavior change and identify invariants: authentication/authorization, untrusted input, path/hash/revision checks, idempotency/concurrency, resource limits, error reporting, audit events, and persistence.
4. Implement using current package conventions and constructor injection. Avoid broad refactors, unverified dependencies, silent fallbacks, and duplicated services.
5. Add or update focused JUnit 5/Mockito tests. Include failure, boundary, and hostile-input cases when applicable.
6. Run targeted tests first (for example `./mvnw -Dtest=RelevantTest test`), then `./mvnw test` when the related change spans modules. Use `clean verify` only when requested or required by changed build configuration.
7. Update the API contract, README, security guidance, or historical verification report only where the behavior or evidence changed. Keep dates and claims accurate.
8. Report changed files, exact commands and outcomes, infrastructure not available, and remaining risks. Never infer a successful full build from a targeted test.

## Stop conditions

- Ask before making a material contract, authorization, data-retention, or execution-policy choice that is not specified.
- Stop and report if test/build failures reveal an unrelated baseline issue; do not hide the failure or broaden the change without justification.
- Never expose secrets in output. If tracked credentials are encountered, identify the configuration file and recommend rotation without reproducing the value.
