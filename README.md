# ResolveAgent AI

ResolveAgent AI is a repository-analysis and patch-review workspace. It combines a Spring Boot service that discovers code issues and coordinates human-reviewed fixes with a React dashboard for managing repositories, findings, proposals, and approvals.

The backend module is named **CodeAgent AI** in the source and API documentation. The dashboard consumes its versioned `/api/v1` API.

## What it does

- Connects GitHub repositories and queues scans that use GitHub security alerts and PMD analysis.
- Stores normalized, deduplicated findings in MongoDB.
- Generates patch proposals through a configured OpenAI-compatible endpoint. Proposals are not applied automatically.
- Requests human approval tied to the exact patch hash.
- After approval, can validate a proposal and create a dedicated GitHub branch and pull request. It does not merge or deploy changes.
- Provides a React dashboard that uses live backend API calls.

## Project layout

| Path | Description |
|---|---|
| [`code-agent/`](code-agent/README.md) | Java 21 and Spring Boot backend, API, scan workflow, approvals, and patch delivery |
| [`codeagent-react-dashboard/`](codeagent-react-dashboard/README.md) | React, TypeScript, and Vite dashboard |
| [`codeagent-react-dashboard/docs/API-CONTRACT.md`](codeagent-react-dashboard/docs/API-CONTRACT.md) | Implemented API routes and request examples |
| [`.github/`](.github/README.md) | Shared ResolveAgent AI prompts, skills, and workspace instructions |

## Run locally

### Backend

Requirements: Java 21+, Docker, and network access to Maven Central for the first Maven wrapper run.

In a terminal:

```bash
cd code-agent
cp .env.example .env
```

Edit `.env` and replace its placeholder password. Start MongoDB and Mailpit, then export the local configuration and run the service:

```bash
docker compose up -d mongodb mailpit
set -a
. ./.env
set +a
./mvnw spring-boot:run
```

The backend listens on `http://localhost:8080`. Mailpit's web UI is at `http://localhost:8025`. Check backend readiness at `http://localhost:8080/actuator/health/readiness`.

### Dashboard

In a second terminal:

```bash
cd codeagent-react-dashboard
cp .env.example .env
npm install
npm run dev
```

The dashboard defaults to `http://localhost:8080` for its API. Set `VITE_API_BASE_URL` in the dashboard `.env` if the backend uses another origin. Sign in with the backend's configured development credentials.

## Checks

Run backend tests from `code-agent/`:

```bash
./mvnw --batch-mode --no-transfer-progress clean verify
```

Build the dashboard from `codeagent-react-dashboard/`:

```bash
npm run build
```

Dashboard browser tests use the configured live backend and existing repository data; see the [dashboard README](codeagent-react-dashboard/README.md) before running them.

## Security and deployment

The local setup is for development, not internet-facing production. The current backend uses a single-user HTTP Basic identity, and its production container intentionally has no Docker socket while the validation runner currently invokes the Docker CLI. Do not mount the host Docker socket into the backend. Replace the development identity and move validation to a separately isolated runner before enabling these workflows in production.

Read the backend's [security policy](code-agent/SECURITY.md) and [deployment guidance](code-agent/README.md#phase-5--security-and-deployment-hardening) before deployment. Never commit populated `.env` files, tokens, passwords, webhook secrets, or approval tokens.

## Further documentation

- [Backend setup, workflows, and implementation evidence](code-agent/README.md)
- [Dashboard setup and behavior](codeagent-react-dashboard/README.md)
- [API contract](codeagent-react-dashboard/docs/API-CONTRACT.md)
- [Shared ResolveAgent AI prompts and skills](.github/README.md)
