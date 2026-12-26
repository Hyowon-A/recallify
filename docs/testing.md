# Testing Recallify

[Local setup](../README.md#local-development) · [CI and deployment](deployment.md)

Use JDK 25, Docker, Node.js 22 and npm. Run `npm --prefix frontend ci` from the root first. The [root Makefile](../Makefile) runs Maven verification followed by Vitest when you call `make test`. Run lint and the frontend build separately.

## Pick a check

Run each command in the directory shown.

| Directory | Command | Coverage |
| --- | --- | --- |
| `backend/` | `./mvnw test` | Unit tests and ArchUnit rules |
| `backend/` | `./mvnw verify` | Unit and integration suites, including PostgreSQL via Testcontainers |
| `backend/` | `./mvnw test -Dtest=GeminiServiceTest,SrsSchedulerTest` | Generation and review logic |
| `backend/` | `./mvnw verify -Dit.test=AuthorizationMatrixIT` | Unit suite plus the selected route integration test |
| `backend/` | `make scan` | Resolve runtime dependencies and scan the generated SBOM with OSV-Scanner |
| `frontend/` | `npm test` | Vitest tests for [JWT handling](../frontend/src/jwt.test.ts) and [review helpers](../frontend/src/srs.test.ts) |
| `frontend/` | `npm run lint && npm run build` | ESLint, TypeScript and Vite |
| `frontend/` | `npm audit --omit=dev --audit-level=high` | Production dependency audit with the CI failure threshold |

## What breaks a test?

- **Changing a route.** [AuthorizationMatrixIT](../backend/src/test/java/com/andy/recallify/AuthorizationMatrixIT.java) compares Spring's registered routes against the matrix and public route list. For protected routes it exercises the owner, another user and an anonymous caller. A new endpoint needs a matching entry. Generation is mocked here.
- **Crossing a module boundary.** [ContextBoundaryTest](../backend/src/test/java/com/andy/recallify/ContextBoundaryTest.java) catches a Study class importing Content or a Content service reaching into Identity repositories.
- **Changing persistence.** [PostgresIT](../backend/src/test/java/com/andy/recallify/PostgresIT.java) starts a shared PostgreSQL 17 container. Tests that commit data need to clean up afterwards. [SetServiceIT](../backend/src/test/java/com/andy/recallify/content/service/SetServiceIT.java) exercises the set service against that database.
- **Changing the quota.** [GeminiRequestLimiterIT](../backend/src/test/java/com/andy/recallify/generation/service/GeminiRequestLimiterIT.java) exercises the database-backed generation limit. Live [performance measurements](performance.md) are separate from normal verification.

## Manual smoke test

1. Open the landing page with the API stopped. Answer the sample quiz, switch to the card and reveal the answer. The readiness message should leave both controls usable.
2. Start the API. Confirm the notice clears when readiness returns `UP`. If the three-minute deadline passed, select **Retry**.
3. With a configured Gemini key, sign in, create a folder and generate a small private set from a text PDF. Review one item, refresh and check the updated progress.
4. Open the private set URL as another user. Confirm that its questions are unavailable.

The optional [pre-commit configuration](../.pre-commit-config.yaml) runs repository checks, Gitleaks, ESLint on relevant files and the test suites. The npm audit runs in frontend CI.
