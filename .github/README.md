# ResolveAgent AI agent customization

This is the single shared customization location for both applications in this workspace.

## Prompts

Open the ResolveAgent AI workspace and type `/` in Copilot Chat to use a task prompt:

- [Master project prompt](./prompts/master.prompt.md)
- [Architecture](./prompts/phase-1-architecture.prompt.md)
- [Discovery and AI](./prompts/phase-2-discovery-ai.prompt.md)
- [Reviewer approval](./prompts/phase-3-approval.prompt.md)
- [Validation and delivery](./prompts/phase-4-validation-delivery.prompt.md)
- [Security and quality](./prompts/phase-5-security-quality.prompt.md)
- [React API integration](./prompts/phase-6-react-api-integration.prompt.md)
- [React UX and accessibility](./prompts/phase-7-react-ux-accessibility.prompt.md)
- [React E2E and release validation](./prompts/phase-8-react-e2e-release.prompt.md)

The master prompt is the canonical summary of actual project scope and invariants. Focused prompts handle single tasks; they do not replace the always-on instructions in [copilot-instructions.md](./copilot-instructions.md).

Phases 6–8 form the frontend completion sequence: integrate verified backend contracts, complete accessible user journeys, then validate end-to-end and document release evidence. They are instructions for future work, not claims that unfinished dashboard features are already implemented.

## Skills

Skills are on-demand workflows for multi-step work:

- [Backend change workflow](./skills/backend-change-workflow/SKILL.md)
- [API contract synchronization](./skills/api-contract-sync/SKILL.md)
- [Runtime validation](./skills/runtime-validation/SKILL.md)

Do not add another prompt/skill copy under `code-agent/.github/` or `codeagent-react-dashboard/.github/`. Update this index when a shared prompt or skill is added, renamed, or removed.
