# Security policy and deployment boundary

## Reporting

Do not include access tokens, SMTP credentials, webhook secrets, approval tokens, or private source code in public bug reports. Rotate any secret that was committed or sent to logs.

## Mandatory controls before internet-facing production use

1. Replace the single-user in-memory `UserDetailsService` / HTTP Basic bootstrap with an organization identity provider (OIDC/OAuth2), distinct developer/reviewer/admin identities, MFA, account lifecycle controls, and authorization claims. The current bootstrap account can be assigned multiple roles and is development-only.
2. Terminate TLS at a trusted reverse proxy or load balancer. Do not expose the application port directly to the public Internet. Configure trusted proxy handling only at that boundary.
3. Move secrets to a secrets manager; rotate GitHub tokens, webhook secret, SMTP credentials, MongoDB credentials, and the bootstrap password.
4. Use a dedicated MongoDB application user with only `readWrite` on the application database, encrypted connections, backups, tested restore procedures, and a controlled index migration process.
5. The built-in rate limiter is per-process and keyed on the socket peer address. For multiple replicas or deployments behind a proxy, use a shared API gateway/Redis limiter and configure trusted proxy IP handling; never trust arbitrary `X-Forwarded-For` values.
6. The Phase 4 sandbox runner currently invokes the Docker CLI. Do **not** mount the host Docker socket into the public-facing web application container: access to that socket is effectively host-root access. Before enabling patch validation in a container deployment, move sandbox execution to a separately isolated runner/VM or a remote container service with a narrowly scoped authenticated API.
7. Use a prebuilt, reviewed sandbox image pinned by digest, with dependencies cached for offline Maven execution. The default image name is a local-development placeholder, not a production trust anchor.
8. Review dependency-check and SpotBugs findings, branch protection, repository token permissions, audit-log retention/access, backup/restore, incident response, and vulnerability response before release.

## Secrets

Use `.env.example` only for local development. For production, provide every required variable in `compose.production.yaml` through a secrets manager or orchestrator; never commit a populated `.env`. Use least-privilege fine-grained GitHub tokens. Approval tokens are single-use and stored as digests; never put raw approval tokens in URLs or logs.

**Configuration hygiene action:** audit the tracked `src/main/resources/application.yml` before any use. Credential-like fallback values in tracked configuration must be treated as exposed: rotate the affected credentials/secrets, remove the fallback values, and require environment or secret-manager injection. Do not copy secret values into documentation, issue reports, or prompts. The documentation-only cleanup does not rotate or remove runtime configuration values.

## Security tests and CI

`./mvnw clean verify` runs unit tests, the MongoDB Testcontainers integration test when Docker is available, and SpotBugs. `./mvnw -Psecurity clean verify` additionally runs OWASP Dependency-Check and fails for CVSS 7.0 or higher. Findings must be triaged rather than suppressed without documented justification.
