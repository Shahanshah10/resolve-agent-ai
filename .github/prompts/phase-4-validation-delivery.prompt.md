---
description: "Change approved-patch validation or pull-request delivery without automatic merge, deployment, or unsafe runner access"
name: "ResolveAgent AI — Validation and Delivery"
argument-hint: "Describe the validation or GitHub delivery requirement"
agent: "agent"
---

Inspect the current patch validator, Docker sandbox runner, GitHub client, approval checks, configuration, and tests before editing. The pipeline validates approved patch hashes and paths, runs the configured test command in a constrained Docker sandbox, and can publish a dedicated branch/pull request.

Preserve these controls:
- Re-read approval state and compare the exact stored patch hash immediately before processing.
- Reject traversal, absolute paths, symlink escapes, binary/forbidden files, and protected paths according to existing policy.
- Execute untrusted repository code only in an isolated resource-limited runner, never in the application process.
- Use a generated branch and explicit refspec; do not accept arbitrary shell commands or caller-selected sandbox images.
- Persist actionable bounded failures; a failure must never produce a pull request.
- Never merge or deploy automatically.

Production Compose intentionally does not mount the Docker socket while the current runner invokes Docker locally. Treat this as a deployment blocker; do not mount the host socket. A production runner requires a separately isolated execution service and a narrowly scoped authenticated interface.

Add focused tests for changed approval/hash, unsafe paths, timeouts, runner failures, branch/refspec behavior, and no-PR-on-failure. Update deployment docs and report exact validation evidence.
