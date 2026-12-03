# Recallify

Turn PDFs into multiple-choice quizzes and flashcards, then review them with spaced repetition.

| Folder | What it is | Details |
| --- | --- | --- |
| `backend/` | Spring Boot API (Java 25, PostgreSQL, PDFBox, Gemini) | [backend/README.md](backend/README.md) |
| `frontend/` | React client (Vite, TypeScript, Tailwind, TanStack Query) | [frontend/README.md](frontend/README.md) |

```mermaid
flowchart LR
    web[React client] --> api[Spring Boot API]
    api --> db[(PostgreSQL)]
    api --> pdf[PDFBox]
    api --> gemini[Gemini API]
    api --> mail[SMTP]
```

## Quick start

Needs Docker and Node.

```bash
make dev    # API on :8080 + Postgres 17 (Docker), then the app on :5173
make down   # stop the backend; data is kept
make test   # backend and frontend tests
```

Generation needs `GEMINI_API_KEY` in `backend/.env` (copy `backend/.env.example`).

## Checks

| Where | Command | Runs |
| --- | --- | --- |
| `backend/` | `./mvnw verify` | unit and integration tests (needs Docker) |
| `frontend/` | `npm run lint && npm test && npm run build` | lint, tests, type-check and build |
| repo root | `pre-commit install` (once) | on each commit: whitespace, YAML, Gitleaks, ESLint, all tests |

CI runs the same checks on push and pull request (`.github/workflows/`), plus a dependency scan for each app.

## Deployment

- **Backend:** Docker image on Render; `render.yaml` deploys the `staging` branch.
- **Database:** Neon PostgreSQL.
- **Frontend:** Vercel (`frontend/vercel.json`).

The launch plan and backlog are in [docs/launch-plan.md](docs/launch-plan.md).
