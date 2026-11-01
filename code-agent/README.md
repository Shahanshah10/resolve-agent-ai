# CodeAgent AI backend

Spring Boot backend for CodeAgent AI. The React dashboard is in [`../codeagent-react-dashboard`](../codeagent-react-dashboard/README.md). Shared VS Code prompts and skills are maintained in [`../.github/`](../.github/README.md).

## Current implementation at a glance

- Repository onboarding and scheduled/manual scan jobs use GitHub metadata/security-alert APIs; the scan worker also checks out the selected revision and runs PMD analysis.
- Findings are normalized, deduplicated, and stored in MongoDB.
- Issue-level patch proposals use the configured local OpenAI-compatible endpoint. Proposals are not applied automatically.
- Approval is bound to the exact patch hash and authenticated reviewer decision.
- Approved proposals may be validated in the configured Docker sandbox and published as a dedicated pull request. The workflow never merges or deploys.
- The React dashboard uses live `/api/v1` calls; dashboard summary values are derived from backend responses rather than a dashboard-summary endpoint.

The local single-user HTTP Basic identity and the mismatch between the Docker CLI sandbox and the socket-free production Compose deployment remain production blockers. Read [`SECURITY.md`](SECURITY.md) before deployment.

For local commands and API request examples, continue below. For prompt workflows, open the ResolveAgent AI workspace and use `/ResolveAgent AI — Master` or one of the focused shared prompts in [`../.github/prompts/`](../.github/prompts/).

## Implementation phases and build evidence

| Phase | Scope | Build results |
|---|---|---|
| 2 — Repository discovery | Repository registration, GitHub integration, scans and findings | [Report](docs/phases/phase-2-repository-discovery/BUILD-RESULTS.md) |
| 3 — Reviewer approval | Email workflow and hash-bound human decisions | [Report](docs/phases/phase-3-reviewer-approval/BUILD-RESULTS.md) |
| 4 — Patch validation and delivery | Safe validation and pull-request creation | [Report](docs/phases/phase-4-patch-delivery/BUILD-RESULTS.md) |
| 5 — Security and deployment hardening | Authorization, rate limits, audit, CI and deployment | [Report](docs/phases/phase-5-security-hardening/BUILD-RESULTS.md) |
| React dashboard phases 6–8 | Maintained in the dashboard project | [Phase guides](../codeagent-react-dashboard/README.md#react-phase-guides-and-build-results) |

This is the single current backend README. Phase 4 and 5 implementation guidance is consolidated below; dated build evidence remains separate under [`docs/phases/`](docs/phases/README.md).

## Phase 2 — Repository discovery

The Phase 2 foundation added repository onboarding, signed GitHub webhooks, durable scan jobs, scheduled/manual scans, security-alert discovery, normalized issues and MongoDB-backed deduplication. Later phases extended scanning with repository checkout and PMD.

**Safety boundary:** this phase only calls GitHub's read APIs for repository metadata, Code Scanning alerts and Dependabot alerts. It does not clone repositories, run repository scripts, compile repository code, run tests, or execute AI-generated code. CI tools may submit a normalized report through the discovery-report API; CodeAgent stores the findings as data only.

## Requirements

- Java 21+
- MongoDB 8 (or a compatible MongoDB server)
- A GitHub fine-grained token with access to the intended repositories and repository metadata / security-alert read permissions. Registration requires push/admin permission because the later PR workflow needs it.
- A webhook secret configured both here and in GitHub

The included `mvnw` bootstraps Maven 3.9.11 on first use if Maven is not installed. It needs network access to Maven Central the first time. The Phase 2 delivery-time check was blocked by DNS/network access; see the dated [Phase 2 build report](docs/phases/phase-2-repository-discovery/BUILD-RESULTS.md). Later results are recorded separately and must not be inferred from that historical snapshot.

## Configure and run

1. Copy `.env.example` to `.env` and replace all placeholder secrets. Never commit `.env`.
2. Start local dependencies with `docker compose up -d` (Docker must be installed).
3. Export the variables from `.env` into the process environment. A shell example:

   ```bash
   set -a
   . ./.env
   set +a
   ./mvnw test
   ./mvnw spring-boot:run
   ```

4. Confirm `GET http://localhost:8080/actuator/health` returns `UP`.

Spring Boot 4 Mongo connection configuration uses `spring.mongodb.uri`; `spring.data.mongodb.auto-index-creation` remains a Spring Data setting. Startup verifies that the selected database matches `MONGODB_DATABASE`.

## API examples

All API endpoints except the signed GitHub webhook and Actuator health/info use HTTP Basic in this local bootstrap. Replace the in-memory local identity with your identity provider before exposing the service. Examples assume `CODE_AGENT_SECURITY_USERNAME` and `CODE_AGENT_SECURITY_PASSWORD` are exported.

### Register a repository

```bash
curl -u "$CODE_AGENT_SECURITY_USERNAME:$CODE_AGENT_SECURITY_PASSWORD" \
  -H 'Content-Type: application/json' \
  -X POST http://localhost:8080/api/v1/repositories \
  -d '{"url":"https://github.com/acme/payments","active":true,"scanScheduleCron":"0 0 2 * * *"}'
```

URLs must be HTTPS on exactly `github.com`, identify one owner/repository, and must not contain credentials, custom ports, query strings, or fragments. The service calls GitHub to verify access and requires read plus push/admin permission. The cron is Spring's six-field syntax; for this implementation the seconds field must be `0`.

### List repositories / trigger a manual scan / poll the durable job

```bash
curl -u "$CODE_AGENT_SECURITY_USERNAME:$CODE_AGENT_SECURITY_PASSWORD" http://localhost:8080/api/v1/repositories
curl -u "$CODE_AGENT_SECURITY_USERNAME:$CODE_AGENT_SECURITY_PASSWORD" -H 'Idempotency-Key: manual-acme-payments-2026-10-26' \
  -X POST http://localhost:8080/api/v1/repositories/REPOSITORY_ID/scans
curl -u "$CODE_AGENT_SECURITY_USERNAME:$CODE_AGENT_SECURITY_PASSWORD" http://localhost:8080/api/v1/scans/SCAN_JOB_ID
```

The scan request returns `202 Accepted`. Repeating a request with the same `Idempotency-Key` for the same repository returns the existing job. If the header is omitted, a fresh key is generated.

API requests may send a restricted `X-Correlation-ID`; otherwise the backend generates one. The response includes `X-Correlation-ID` and the backwards-compatible `X-Request-Id`. Operational workflow logs and security audit records use this identifier. `GET /api/v1/activity?page=0&size=50` returns paginated mutation/failure audit history for developer, reviewer, and admin roles without request bodies, credentials, or remote addresses.

Every `/api/` request emits a structured `api_request` log with method, path (without query parameters), status, duration, outcome, and correlation ID. Handled API exceptions emit `api_exception` logs with status, exception type, and correlation ID; exception messages, request bodies, credentials, and tokens are not logged.

### Signed GitHub webhook

Configure the repository webhook URL as `https://YOUR_HOST/api/v1/webhooks/github`, choose relevant push, pull request, workflow run, code scanning alert and Dependabot alert events, and set the same `GITHUB_WEBHOOK_SECRET` on both sides. GitHub sends `X-Hub-Signature-256`, `X-GitHub-Delivery`, and `X-GitHub-Event`.

```bash
# Use GitHub's webhook delivery UI for real signature verification; don't send unsigned JSON.
```

Signatures are computed over the exact raw request bytes using HMAC-SHA256 and compared in constant time. Missing configuration, malformed signatures, and mismatches fail closed. Duplicate delivery IDs are idempotent. Payloads larger than 1 MiB are rejected.

Managed pull requests are also reconciled against GitHub's authenticated pull-request API every 60 seconds by default (`PULL_REQUEST_RECONCILIATION_DELAY_MS` adjusts the delay). This recovers merge/close/reopen lifecycle updates if a webhook delivery is missed. Only a GitHub-confirmed merge archives the associated issues from the active issue list and records the merge commit SHA and date in PR history. Closed, unmerged PRs keep their issues locked.

### Submit a static-analysis/dependency/compile/test report

A trusted CI job can submit normalized findings. This endpoint never runs the submitted commands or code.

```bash
curl -u "$CODE_AGENT_SECURITY_USERNAME:$CODE_AGENT_SECURITY_PASSWORD" \
  -H 'Content-Type: application/json' \
  -X POST http://localhost:8080/api/v1/repositories/REPOSITORY_ID/discovery-reports \
  -d '{
    "source":"static-analysis",
    "revision":"0123456789abcdef0123456789abcdef01234567",
    "findings":[{
      "ruleId":"java/sql-injection",
      "title":"Potential SQL injection",
      "description":"Query includes untrusted input.",
      "filePath":"src/main/java/example/QueryService.java",
      "severity":"high",
      "confidence":"high",
      "evidence":"Static analyzer report reference 17",
      "fingerprint":"scanner-stable-fingerprint-17"
    }]
  }'
```

`source` can identify `static-analysis`, `dependency-scan`, `compilation`, `test-failure`, or another trusted report source. The issue service normalizes severity, truncates untrusted text fields, validates repository-relative paths, and hashes fingerprints. Findings are not treated as verified merely because they were submitted.

### List issues

```bash
curl -u "$CODE_AGENT_SECURITY_USERNAME:$CODE_AGENT_SECURITY_PASSWORD" \
  'http://localhost:8080/api/v1/issues?repositoryId=REPOSITORY_ID&page=0&size=50'
```

Page size is capped at 100. Issues are deduplicated by a MongoDB unique compound index over repository, source revision, file path, rule ID and fingerprint. Concurrent insert races are handled against that index.

## Data model and processing

- `repository_registrations`: canonical URL, owner/repo, default branch, active flag, schedule, timestamps and optimistic version.
- `scan_jobs`: idempotency key, trigger, status, attempt count, lease, retry time and outcome. Workers claim a job atomically with `findAndModify`; expired `PROCESSING` leases are reclaimable after a crash. Retries are bounded.
- `repository_scans`: each processing attempt and its outcome.
- `code_issues`: normalized evidence and source revision with unique deduplication index.
- `webhook_deliveries`: unique GitHub delivery ID and outcome.

The scan worker reads GitHub repository metadata, current revision and supported security-alert APIs, checks out the selected revision, and runs PMD analysis. GitHub 403/404 responses for individual security-alert features are treated as “feature unavailable / token lacks that permission”; other API failures fail the scan and are retried up to `SCAN_MAX_ATTEMPTS`.

### Phase 2 build status (historical snapshot)

- Java runtime available: OpenJDK 21.0.12.
- `./mvnw -version`: **blocked before build** because Maven is not installed and DNS resolution for `repo.maven.apache.org` failed (`curl: (6) Could not resolve host`).
- Consequently, Maven compilation, JUnit tests, dependency vulnerability scan and SCA have **not been run** here. Do not interpret this as a passing build. Run `./mvnw clean verify` in an environment with Maven Central access before merging.

### Phase 2 scope limits (historical)

- This phase does not clone repositories or parse arbitrary source trees; discovery comes from GitHub Code Scanning / Dependabot and trusted report uploads.
- GitHub API pagination is limited to the first 100 open alerts per alert type; add cursor/Link-header pagination before relying on this for large repositories.
- API identities are still the Phase 1 local in-memory bootstrap; use a real identity provider and fine-grained developer/reviewer roles before production.
- Add Testcontainers-backed MongoDB integration tests, OpenAPI, rate limiting, metrics, static analysis and dependency/SCA CI gates in the next hardening pass.
- No AI analysis, patch generation, approval, sandbox validation, pull-request creation, merge or deployment is implemented in Phase 2.

## Phase 3 — human approval workflow

### Configuration

Set these environment variables before starting the application:

```dotenv
CODE_AGENT_APPROVAL_REVIEWERS=local-admin=reviewer@example.com
CODE_AGENT_APPROVAL_TOKEN_TTL=PT24H
CODE_AGENT_PUBLIC_BASE_URL=http://localhost:8080
SMTP_HOST=localhost
SMTP_PORT=1025
SMTP_AUTH=false
SMTP_STARTTLS=false
```

`CODE_AGENT_APPROVAL_REVIEWERS` is an administrator-managed allowlist in `username=email` format; multiple entries are comma-separated. A decision requires both (1) a valid authenticated Spring Security identity whose username is in this allowlist and (2) the matching one-time token delivered to that reviewer. The raw token is never stored: MongoDB stores only its SHA-256 digest. Tokens use 32 bytes from `SecureRandom`, expire (24 hours by default; maximum seven days), and are tied to the SHA-256 hash of the exact patch contents.

The current Phase 1/2 security setup is a local-development in-memory identity provider. Before internet-facing production use, replace it with an organization identity provider, enforce MFA, and provision reviewer identities from a trusted directory. An email address in configuration is an allowlist destination, not proof of mailbox ownership by itself.

### API examples

Create a patch proposal (the server computes the patch hash and emails every configured reviewer):

```bash
curl -u "$CODE_AGENT_SECURITY_USERNAME:$CODE_AGENT_SECURITY_PASSWORD" \
  -H 'Content-Type: application/json' \
  -X POST http://localhost:8080/api/v1/patch-proposals \
  -d '{"repositoryId":"repo-id-from-phase-2","title":"Handle null player count","patchContent":"diff --git a/src/Player.java b/src/Player.java\n--- a/src/Player.java\n+++ b/src/Player.java\n@@ -1 +1 @@\n-int count = dto.getCount();\n+int count = dto.getCount() == null ? 0 : dto.getCount();"}'
```

Check an approval (authenticated reviewer only):

```bash
curl -u 'local-admin:YOUR_PASSWORD' \
  http://localhost:8080/api/v1/approvals/APPROVAL_ID
```

Approve or reject. Keep the token in the POST body rather than the URL to avoid access-log leakage:

```bash
curl -u 'local-admin:YOUR_PASSWORD' \
  -H 'Content-Type: application/json' \
  -X POST http://localhost:8080/api/v1/approvals/APPROVAL_ID/decision \
  -d '{"token":"TOKEN_FROM_REVIEW_EMAIL","decision":"APPROVE","comment":"Reviewed the proposed change"}'
```

Use `"decision":"REJECT"` to reject. Retrying the same decision with the same authenticated reviewer and token returns the recorded decision; attempting the opposite decision conflicts. A patch proposal is marked `APPROVED` only after every generated reviewer request approves it; any rejection marks it `REJECTED`. The API does not merge or deploy code.

### SMTP testing

The existing `compose.yaml` includes Mailpit on `http://localhost:8025` and SMTP on `localhost:1025`. Start it with `docker compose up -d`; create a proposal and inspect the email in Mailpit. Email templates are in `src/main/resources/templates/approval-email.html` and `approval-email.txt`.

### Phase 3 tests

Run `./mvnw test` or `./mvnw clean verify` with Maven Central reachable. Tests cover proposal hash generation, configured reviewer notification, unauthorized reviewer rejection, invalid-token rejection, and controller authentication. No repository scripts or generated patch code are executed by the approval workflow.

## Phase 4 — Safe patch validation and GitHub delivery

The pipeline accepts only fully approved proposals, recomputes and compares the SHA-256 patch hash, validates changed paths and unified-diff hunk structure, applies the unchanged approved patch on a generated branch, runs the configured Maven tests in a constrained sandbox, and pushes only that branch before opening a pull request. Malformed hunks are rejected before Git applies the patch. It never merges or deploys.

The runner uses a fixed command (`mvn -o -B test`) and an administrator-configured image. The image must contain Maven and all dependencies because the sandbox has no network access. Resource controls include a read-only source mount/root filesystem, dropped capabilities, `no-new-privileges`, limits for memory/CPU/processes, bounded temporary storage, and execution time. Do not accept caller-selected images or shell commands.

Required deployment settings include:

```dotenv
GITHUB_TOKEN=REPLACE_WITH_LEAST_PRIVILEGE_TOKEN
CODE_AGENT_SANDBOX_IMAGE=codeagent-maven-sandbox:21
CODE_AGENT_SANDBOX_TIMEOUT=PT5M
CODE_AGENT_GIT_TIMEOUT=PT30S
CODE_AGENT_SANDBOX_MEMORY_MB=1024
CODE_AGENT_SANDBOX_CPUS=2
CODE_AGENT_SANDBOX_PIDS=128
CODE_AGENT_MAX_PATCH_BYTES=500000
CODE_AGENT_BRANCH_PREFIX=codeagent/approved-
```

The token needs repository read, branch push, and pull-request permissions. Keep it in secret configuration, never source control or logs. Retry after a failed attempt creates a new attempt; an already-created successful PR is returned idempotently. See the [Phase 4 build report](docs/phases/phase-4-patch-delivery/BUILD-RESULTS.md).

## Phase 5 — Security and deployment hardening

Phase 5 added endpoint role authorization, stateless security configuration and secure headers, bounded per-process API/webhook rate limiting, durable security audit events, explicit MongoDB indexes, CI/static-analysis/dependency-scan configuration, and Docker/Compose deployment examples. These controls are defense-in-depth, not a production-readiness certification.

### Build and tests

Prerequisites: Java 21 and network access to Maven Central. Docker is needed for the MongoDB Testcontainers test.

```bash
./mvnw --batch-mode --no-transfer-progress clean verify
```

The optional security profile runs OWASP Dependency-Check and fails at CVSS 7.0 or above:

```bash
NVD_API_KEY=REPLACE_WITH_NVD_KEY \
  ./mvnw --batch-mode --no-transfer-progress -Psecurity clean verify
```

Review SpotBugs and Dependency-Check reports. Do not suppress findings without documented triage.

### Local services

```bash
docker compose up -d mongodb mailpit
./mvnw spring-boot:run
```

Mailpit's UI is available at `http://localhost:8025`; its SMTP port is `1025`. The local MongoDB Compose service is for development and does not provide production database authentication.

### Production-like Compose check

Review [`SECURITY.md`](SECURITY.md), create a secret-filled `.env` with every variable required by `compose.production.yaml` (do not use local-development defaults), and never commit it. Then validate the deployment configuration:

```bash
docker compose --env-file .env -f compose.production.yaml config -q
./mvnw --batch-mode --no-transfer-progress clean verify
docker compose --env-file .env -f compose.production.yaml up --build -d
docker compose --env-file .env -f compose.production.yaml ps
curl --fail http://127.0.0.1:${SERVER_PORT:-8080}/actuator/health/readiness
```

Keep the application behind TLS ingress with restricted network access. Use a dedicated MongoDB application user, least-privilege GitHub token, secret manager, backups, and tested restore procedures.

### Known production blockers

- Authentication is still a local single-user HTTP Basic identity bootstrap, not an organization identity provider with MFA and distinct user identities.
- The validation runner invokes the Docker CLI, but the production application image does not include that CLI and production Compose does not mount `/var/run/docker.sock`. This intentionally fails closed. Do not mount the host Docker socket; move execution to a separately isolated runner before enabling production validation.
- The built-in rate limiter is process-local; replicas need a shared gateway or limiter.
- Docker deployment, OWASP scan, Testcontainers, and production workflows must be independently validated in their intended environments.

See the dated [Phase 5 build report](docs/phases/phase-5-security-hardening/BUILD-RESULTS.md) and [security policy](SECURITY.md).
