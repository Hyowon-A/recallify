# Recallify backend

Spring Boot API: accounts, folders, sets, MCQs, flashcards, PDF generation with Gemini, spaced repetition and scores.

Java 25 · Spring Boot 4.2 · PostgreSQL 17 · Flyway · PDFBox · Gemini API

[Architecture and generation sequence](../docs/architecture.md) · [Testing](../docs/testing.md) · [Benchmarks](../docs/performance.md) · [Deployment](../docs/deployment.md)

## Run locally

Needs Docker. From `backend/`:

```bash
cp .env.example .env   # optional locally; needed for generation, Google sign-in and email
make up                # API on http://localhost:8080 + Postgres 17
make logs              # follow API logs
make down              # stop; data persists in the postgres_data volume
```

`make help` lists the rest (`build`, `ps`, `test`, `unit-test-coverage`, `scan`).

Without a Gemini key the app still runs; generation is unavailable. Without SMTP settings, password-reset email is unavailable.

## Configuration

Set environment variables, or put them in `backend/.env`. `.env.example` lists every variable; all are required in production except `PORT` (default `8080`).

| Variable | Purpose |
| --- | --- |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL connection (Compose overrides these locally) |
| `DB_SSLMODE` | `require` in production (Neon needs TLS); defaults to `disable` |
| `JWT_SECRET_KEY` | At least 32 random bytes: `openssl rand -base64 48` |
| `CORS_ORIGINS` | Comma-separated frontend origins; default `http://localhost:5173` |
| `GEMINI_API_KEY` | Gemini key for generation |
| `GENERATION_ENABLED` | `false` turns generation off (routes return 503); needs a restart |
| `GOOGLE_CLIENT_ID` | Google sign-in; must match the frontend's `VITE_GOOGLE_CLIENT_ID` |
| `SPRING_MAIL_HOST`, `_PORT`, `_USERNAME`, `_PASSWORD` | SMTP for password-reset codes. Free Render instances block port 587; use a provider that accepts 2525 |
| `MAIL_FROM` | Sender address verified with the SMTP provider; defaults to `SPRING_MAIL_USERNAME` |

Built-in limits: 5 MB per PDF, text from the first 50 pages, 10 generations per user per UTC calendar month. Generation and PDF extraction share two concurrent slots per API instance, and each account can have one request waiting or running (a second returns 409). A request waits up to 20 seconds for a slot, then returns 503 with `Retry-After`. Neither response charges the monthly quota.

## Code layout

Base package `com.andy.recallify`, split into four contexts:

<img src="../docs/images/backend-modular-monolith.drawio.svg" alt="Dependencies between the four backend contexts: Content calls Generation through GenerationApi and Study through StudyProgressApi and ScoreApi. Generation calls Identity through IdentityUserLookup." width="700">

| Context | Owns |
| --- | --- |
| `identity` | users, login, tokens, password reset, Google sign-in |
| `content` | folders, sets, MCQs, flashcards (and the generation routes) |
| `study` | spaced-repetition state, scores |
| `generation` | PDF text extraction, Gemini calls, monthly quota |

Contexts talk only through their `api/` interfaces, and reference each other by id, never by JPA relation. `ContextBoundaryTest` (ArchUnit) fails the build if one reaches into another's internals. Shared JWT and security code is in `shared/security`.

## Database

Flyway migrates the schema at startup from `src/main/resources/db/migration/` (`V1__baseline.sql`, `V2__...`), and Hibernate only validates it. Add a new `V<n>__name.sql` for changes; never edit one that has been applied.

## Tests

| Command | Runs |
| --- | --- |
| `make test` | unit tests (`*Test`) |
| `./mvnw verify` | unit + integration tests (`*IT`, real Postgres via Testcontainers; needs Docker). CI runs this. |
| `make unit-test-coverage` | `verify` plus a JaCoCo summary; report in `target/site/jacoco/index.html` |
| `make scan` | OSV-Scanner on runtime dependencies (needs Docker) |

`make test` here runs unit tests only. From the repo root, `make test` runs the backend unit and integration tests, then the frontend tests.

Single test: `./mvnw test -Dtest=SetServiceTest#methodName`.
Integration tests share one container, so tests that commit must delete their rows.

## Deploy

Build the `Dockerfile` and run it with your environment variables:

```bash
docker build -t recallify-backend .
docker run -d -p 8080:8080 --env-file /secure/path/recallify.env recallify-backend
```

Staging runs on Render from the `staging` branch (`render.yaml` at the repo root), with Neon PostgreSQL. Render checks `/actuator/health/readiness`. Put HTTPS in front of the container (Render does this for you). The app shuts down gracefully within 20 seconds.

## Authentication

Send `Authorization: Bearer <accessToken>` on every route except the public ones: register, login, Google sign-in, refresh, the three password-reset routes, and `GET /actuator/health` and its probe paths.

- **Access tokens** last 15 minutes, **refresh tokens** 7 days. They're told apart by the `token_type` claim; protected routes accept access tokens only.
- **Refresh** (`POST /api/user/refresh`) accepts only the refresh token stored for that user. Logout clears it.
- **Passwords** need at least 10 non-space characters, including an uppercase letter and a number.
- **Google sign-in** verifies the ID token and accepts only verified Gmail or Workspace accounts. Signing in with Google on an existing account resets its password and refresh token.

Ownership is checked in the services. When adding a route, check it explicitly.

## API

All routes are under `/api` except the `/ai` utilities.

**User** `/api/user`

| Route | Does |
| --- | --- |
| `POST /register`, `POST /login`, `POST /google` | Sign up or sign in; returns tokens |
| `POST /refresh` | New access token from a refresh token |
| `POST /logout` | Invalidate the refresh token |
| `PUT /edit` | Update name or password; returns new tokens |
| `DELETE /me` | Delete the account and all its data |
| `POST /sendResetCode`, `POST /verifyResetCode`, `PUT /resetPassword` | Password reset by emailed code |

**Folders** `/api/folder`

| Route | Does |
| --- | --- |
| `GET /my` | List your folders |
| `POST /create`, `POST /edit` | Create, rename or change visibility |
| `DELETE /delete/{folderId}` | Delete a folder and its sets |
| `GET /{folderId}/sets` | List a folder's sets |

**Sets** `/api/set`

| Route | Does |
| --- | --- |
| `GET /my`, `GET /meta/{setId}` | List your sets; one set's details and counts |
| `POST /create` | Create a set (needs `folderId`) |
| `POST /edit` | Change the title or visibility, or delete items |
| `POST /copy/{sourceSetId}` | Copy a set into your folder (needs `folderId`) |
| `DELETE /delete/{setId}` | Delete a set |

**Study content** `/api/mcq` and `/api/flashcard`

| Route | Does |
| --- | --- |
| `POST /generate-from-pdf` | Multipart `setId` (public UUID), `count`, `level`, `file`: generate and save items |
| `GET /get/{setId}` | Items in a set |
| `POST /SRS/update/{id}` | Record a review grade; the server computes the next interval |

**Scores and quota**

| Route | Does |
| --- | --- |
| `POST /api/score/store`, `GET /api/score/get/{setId}` | Save a quiz score; score history |
| `GET /api/generation/requestsRemaining` | Generations left this month |

Utility routes the app doesn't use (authenticated): `POST /api/upload/pdf`, `POST /ai/generateMcqs`, `POST /ai/generateFlashcards`.

## Troubleshooting

- **401:** the access token expired; refresh it or log in again.
- **CORS error:** add the frontend's origin to `CORS_ORIGINS`.
- **Can't reach the database:** `docker compose logs db` locally; in production check `DB_*` and `DB_SSLMODE=require`.
- **Generation fails:** check `GEMINI_API_KEY`, `GENERATION_ENABLED`, and that the PDF has extractable text.
