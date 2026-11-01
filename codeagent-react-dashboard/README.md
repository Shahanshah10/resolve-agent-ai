# CodeAgent AI dashboard

React 18, TypeScript, and Vite dashboard for the CodeAgent AI Spring Boot backend. The dashboard uses live API calls; it does not include demo mode, seeded data, or a mock API adapter.

## Requirements

- Node.js 20.19+ or 22.12+
- npm
- A running CodeAgent AI backend (default: `http://localhost:8080`)

## Run locally

```bash
npm install
cp .env.example .env
npm run dev
```

Set `VITE_API_BASE_URL` in `.env` to the backend origin and restart Vite after changing it:

```dotenv
VITE_API_BASE_URL=http://localhost:8080
```

Sign in through the dashboard's sign-in dialog with the backend username and password. The dashboard validates credentials with `GET /api/v1/info`, keeps them in browser `sessionStorage` for the current tab, and reuses them for API requests. Requests identify themselves as XMLHttpRequests; the backend returns `401` without a `WWW-Authenticate` challenge for these requests, so expired or missing credentials are handled in the dashboard instead of opening the browser's repeated HTTP Basic password popup. Connecting a repository uses the active session and does not ask for the password again. Do not use the development identity or expose HTTP Basic over an untrusted network; use TLS and a production identity provider before deployment.

## Build and browser tests

```bash
npm run build
npm run test:e2e
```

The shared [Phase 6–8 prompts](../.github/README.md) describe the React completion path: verified live API integration, accessible/responsive UX completion, then safe end-to-end validation and release evidence.

## React phase guides and build results

| Phase | Guide | Build results |
|---|---|---|
| 6 — API integration | [Guide](docs/phases/phase-6-react-api-integration/README.md) | [Build results](docs/phases/phase-6-react-api-integration/BUILD-RESULTS.md) |
| 7 — UX and accessibility | [Guide](docs/phases/phase-7-react-ux-accessibility/README.md) | [Build results](docs/phases/phase-7-react-ux-accessibility/BUILD-RESULTS.md) |
| 8 — E2E and release validation | [Guide](docs/phases/phase-8-react-e2e-release/README.md) | [Build results](docs/phases/phase-8-react-e2e-release/BUILD-RESULTS.md) |

The Playwright tests use the configured live backend and pre-existing repository data. They do not create or delete repository fixtures. The scan test verifies the action is available but does not enqueue a scan. Start the backend and configure compatible test credentials before running the browser tests. Docker is not required for the frontend build.

The repository and issue browser tests read `CODE_AGENT_SECURITY_USERNAME` (default `local-admin`) and `CODE_AGENT_SECURITY_PASSWORD` from the process environment. The authentication-dialog test uses mocked API responses and does not need live credentials.

## API integration

All application requests use the versioned `/api/v1` endpoints implemented by the Spring backend. The dashboard derives summary cards from repository, issue, and proposal responses; there is no `/api/dashboard/summary` endpoint. See [the API contract](./docs/API-CONTRACT.md) for routes and payloads, and the backend [README](../code-agent/README.md) for setup.

## Security and behavior

- The UI is not a security boundary. The backend enforces authorization, reviewer identity, approval expiry/replay prevention, patch-hash binding, and audit behavior.
- A proposed patch is not applied by the dashboard. Validation/publication is a separate backend action and must follow approval.
- Validation and scan jobs are queued by the backend. The dashboard currently does not provide complete background-job polling or a live audit feed.
- API errors are shown in the UI; an unavailable backend or missing API base URL does not fall back to sample data.

## Source structure

```text
src/
  api/          typed backend clients, DTOs, and mappers
  components/   shared dashboard components
  pages/        overview, repositories, issues, patch review, approvals, audit, settings
  App.tsx       page state and live API orchestration
  styles.css    dashboard styling
e2e/            Playwright browser validation
```
