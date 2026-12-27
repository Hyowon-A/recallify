# CI and deployment

[Local setup](../README.md#local-development) · [Testing](testing.md) · [Backend configuration](../backend/README.md#configuration)

<img src="images/deployment.drawio.svg" alt="Deployment flow: a developer pushes a feature branch to GitHub and opens a PR to staging. GitHub Actions runs CI, and merging deploys to staging. A release PR from staging to main runs CI again, and production deploys from main. The frontend is hosted on Vercel, the backend on Render and PostgreSQL on Neon." width="800">

## Which changes run CI?

Both workflows accept manual dispatch. Automatic runs cover pull requests and pushes to `main` when paths match. Each workflow includes its own YAML file in its filter. Editing only the root README or `docs/` does not trigger either workflow. Editing `backend/benchmarks/README.md` matches the backend filter.

```mermaid
flowchart TD
    Event["Pull request or push to main"] --> B{"Backend paths changed?"}
    Event --> F{"Frontend paths changed?"}
    B -->|Yes| Verify["Maven tests and packaging"]
    B -->|Yes| OSV["Runtime dependency scan"]
    Verify --> Image["Validate Compose and build image"]
    F -->|Yes| Audit["npm ci and production audit"]
    Audit --> UI["Lint, test and build"]
```

- [Backend CI](../.github/workflows/backend-ci.yml) uses Java 25. The verification job runs unit tests, Failsafe integration tests, packaging, Compose validation and a Docker build. A separate job runs [make scan](../backend/Makefile) with [OSV configuration](../backend/osv-scanner.toml).
- [Frontend CI](../.github/workflows/frontend-ci.yml) uses Node.js 22. The audit runs after a clean install and blocks subsequent steps for high or critical production findings.

## Hosting

| Component | Configuration | What to verify |
| --- | --- | --- |
| React on Vercel | [SPA rewrites](../frontend/vercel.json) and [client config](../frontend/src/config.ts) | Set `VITE_API_URL` to the API origin without `/api`. Reload a nested URL directly. |
| Spring Boot on Render | [Staging blueprint](../render.yaml) and [Dockerfile](../backend/Dockerfile) | The staging service tracks `staging`, filters `backend/**` and `render.yaml` and uses `checksPass`. Check the deployed commit. |
| PostgreSQL on Neon | [Application settings](../backend/src/main/resources/application.yml) | Use the direct host for Flyway and `DB_SSLMODE=require`. Confirm migration and Hibernate validation succeeded. |

The Render blueprint covers the staging API. Production is configured separately. The workflows build and verify code. They contain no production promotion job. A push to `staging` alone is outside their push filters, so check which results Render sees for the actual revision.

Keep database credentials, the JWT secret, Gemini key and SMTP credentials on the server. Set `CORS_ORIGINS` to the corresponding frontend origin. Google sign-in uses the same client ID on both sides. Register the browser origin with Google. See the [frontend settings](../frontend/README.md#configuration).

## Readiness and cold starts

[Landing.tsx](../frontend/src/pages/Landing.tsx) requests `GET /actuator/health/readiness` when the page mounts. The [security configuration](../backend/src/main/java/com/andy/recallify/shared/security/SecurityConfig.java) permits anonymous health requests. [Vite](../frontend/vite.config.ts) proxies the same path in development.

1. A successful HTTP response with JSON `status` equal to `UP` ends the check. A host's HTML loading page cannot satisfy it.
2. After two seconds the client shows a status message. It schedules the next check five seconds after an unsuccessful response.
3. After three minutes the client cancels pending work and offers **Retry**. Leaving the page also cancels the request and timers.

## Release checks

Check readiness, then sign in and load a folder to exercise the database. Generate a small set if the environment has a Gemini key and available quota. Test a deep link and a review update before promoting the verified revision. Readiness alone cannot confirm these integrations.

For a schema change, add a new versioned [Flyway migration](../backend/src/main/resources/db/migration/). Check backward compatibility before rolling application code back. A previous container image will not reverse a migration.
