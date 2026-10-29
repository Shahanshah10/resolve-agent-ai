# Phase 5 build and validation results

Date: 2026-10-28

> The results below are a historical snapshot of Phase 5 delivery checks. A follow-up local test/build verification from 2026-10-29 is recorded after the snapshot; it does not retroactively verify Docker, Testcontainers, SpotBugs, Dependency-Check, or production deployment.

## Results actually observed in this environment

- OpenJDK 21.0.12 is available.
- The uploaded source ZIP was extracted and the original project POM was inspected.
- The Phase 5 security configuration, rate-limit classes, security-audit classes, and Mongo index/domain changes were added.
- The changed security Java classes and changed MongoDB-index/domain classes compiled with `javac --release 21` against the dependency jars embedded in the previously supplied application artifact.
- Official upstream metadata was checked for version selection: Spring Boot 4.1.2 supports Java 21; JGit 7.8.0.202609011348-r is published; SpotBugs Maven Plugin 4.10.5.0 and OWASP Dependency-Check Maven 13.0.0 are published; Spring Boot 4.1.2 manages Testcontainers 2.0.5. This confirms artifact/version availability and documented compatibility, not a resolved full dependency tree or a clean CVE scan.
- `./mvnw -version` could not bootstrap Maven because DNS resolution for `repo.maven.apache.org` failed (`curl: (6) Could not resolve host`).

## Not verified

The following were **not run successfully** and must not be interpreted as passing:

- Full Maven compilation of the complete application.
- JUnit/Spring integration test execution, including the new Testcontainers MongoDB test.
- SpotBugs analysis.
- OWASP Dependency-Check / current CVE review.
- Docker image build or Compose validation against an installed Docker daemon.
- SMTP, GitHub webhook, GitHub API, or pull-request end-to-end testing.
- Production deployment, identity-provider integration, backups, or disaster recovery.

A standalone `javac` attempt for the complete project was not possible because the supplied previous application artifact did not contain JGit and test-scoped dependencies. This is not evidence of a source compilation failure in Maven; Maven dependency resolution was unavailable. The new Testcontainers dependencies and plugin versions have not been resolved in this environment.

## Required verification in a network-enabled CI runner

```bash
java -version
./mvnw --batch-mode --no-transfer-progress clean verify
NVD_API_KEY="$NVD_API_KEY" ./mvnw --batch-mode --no-transfer-progress -Psecurity clean verify
docker build --pull -t code-agent:phase5 .
docker compose --env-file .env -f compose.production.yaml config -q
```

Run the MongoDB integration test with Docker available. Review the OWASP Dependency-Check and SpotBugs reports, and resolve or document each high-severity finding before release.

## Follow-up verification (2026-10-29)

The following checks were run against the current working tree after the Phase 5 snapshot:

| Check | Result | Evidence |
|---|---|---|
| `./mvnw --batch-mode --no-transfer-progress test` | **Passed** | 152 tests; 0 failures, 0 errors, 0 skipped |
| Dashboard `npm run build` | **Passed** | TypeScript project build and Vite production bundle |
| Dashboard `npm run test:e2e` | **Passed** | 3 Playwright tests; 0 failures |

These follow-up checks do not constitute a full `clean verify`, CVE scan, Docker image/Compose deployment, or production readiness sign-off. Docker was unavailable.
