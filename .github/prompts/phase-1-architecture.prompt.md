---
description: "Assess or make a scoped architecture change in the existing ResolveAgent AI applications"
name: "ResolveAgent AI — Architecture"
argument-hint: "Describe the architecture question or bounded change"
agent: "agent"
---

Inspect the existing backend and dashboard before making architecture or foundation changes. Do not generate a duplicate skeleton.

For an assessment, report evidence-backed modules, dependencies, API boundaries, data flow, security assumptions, tests, and gaps. For implementation, change only the requested concern, follow existing package and dependency conventions, update relevant docs, and add focused tests.

Verify controller mappings, DTOs, Maven dependency management, Spring configuration, and frontend API clients before proposing contracts. Clearly label any future-state proposal. Do not add a dependency or architecture layer unless it is required and compatible.

Run the narrowest applicable Maven or npm check. Report actual results; do not claim compilation, tests, or production readiness without verification.
