# Recallify Backend

Spring Boot REST API for Recallify. It handles authentication, folders, folder-owned study sets, MCQs, flashcards, PDF extraction, Gemini generation, SRS metadata, scores, and password reset email.

## Stack

- Java 25
- Spring Boot 3.5
- Spring Web
- Spring Security with JWT
- Spring Data JPA
- PostgreSQL
- Apache PDFBox
- Apache Lucene
- Google Gemini API
- Spring Mail
- Maven Wrapper

## Project Layout

```text
backend/
  src/main/java/com/andy/recallify/
    RecallifyApplication.java
    identity/      authentication, profile, password reset, identity API
    content/       folders, sets, MCQs, flashcards
    study/         scores, spaced repetition, study API
    generation/    PDF upload, Gemini API, generation API
    shared/
      security/    JWT utilities, auth filter, security config
  src/main/resources/
    application.yml
  docker-compose.yml  local API and PostgreSQL
  Dockerfile  Java 25 build and non-root runtime, used locally and in production
```

## Architecture

```mermaid
flowchart LR
    client[Frontend] --> api[Spring Boot API]
    api --> security[JWT filter]
    api --> identity[Identity context]
    api --> content[Content context]
    content -->|identity API| identity
    content -->|study API| study[Study context]
    content -->|generation API| generation[Generation context]
    generation --> pdf[PDFBox]
    generation --> gemini[Gemini API]
    identity --> mail[SMTP mail]
    identity --> db[(PostgreSQL)]
    content --> db
    study --> db
```

## Requirements

For local development, install Docker with Docker Compose. Compose provides Java and PostgreSQL; Gemini and SMTP credentials are only needed for generation and password reset email.

For running outside Docker:

- Java 25
- PostgreSQL database
- Gemini API key
- SMTP account for password reset email

## Environment

The app imports `optional:file:.env[.properties]` from the backend working directory. You can provide values through process environment variables or `backend/.env`.

```properties
DB_HOST=localhost
DB_PORT=5432
DB_NAME=recallify
DB_USERNAME=postgres
DB_PASSWORD=postgres
GEMINI_API_KEY=...
GENERATION_ENABLED=true   # false = kill switch, generation routes return 503
JWT_SECRET_KEY=replace-with-at-least-32-bytes
GOOGLE_CLIENT_ID=your-google-web-client-id
SPRING_MAIL_HOST=smtp.example.com
SPRING_MAIL_PORT=587
SPRING_MAIL_USERNAME=...
SPRING_MAIL_PASSWORD=...
PORT=8080
```

Notes (Compose overrides database settings for local development):

- `server.port` defaults to `8080`.
- PostgreSQL is configured with `sslmode=require`.
- `spring.jpa.hibernate.ddl-auto` is `validate`, so the database schema must already be prepared.
- Apply `db/migrations/2026-10-25-add-reset-code-attempt-count.sql` before deploying the reset-code lockout change.
- Apply `db/migrations/2026-10-27-add-session-version.sql` before deploying access-token session invalidation.
- Apply `db/migrations/2026-10-31-add-set-public-id.sql` before deploying opaque set IDs.
- Apply `db/migrations/2026-11-07-add-user-generation-quota.sql` before deploying the per-user limit of 60 generations per UTC month.
- Multipart uploads are limited to `80MB`.
- Health/info actuator endpoints are exposed.

## Run Locally

From `backend/`, run `make help` to list the Docker and scan commands. `make up` starts local Docker, `make down` stops it while preserving database data, and `make logs` follows backend logs. `make build` builds the image and `make ps` shows container status.

```bash
docker compose up --build -d
```

Compose starts the API and a local PostgreSQL 17 database, waits for database readiness, and creates/updates tables using Hibernate. Database settings point to the local container, overriding any remote `DB_*` values in `.env`. Data persists in the `postgres_data` volume across restarts.

Compose reads optional Gemini, Google OAuth, JWT, and SMTP settings from `.env`. The default JWT secret and database credentials are for local development only. Without Gemini/SMTP credentials, generation and password reset email are unavailable.

View logs or stop the stack (preserving database data):

```bash
docker compose logs -f backend
docker compose down
```

The API listens on:

```text
http://localhost:8080
```

## Run In Production

Build the image from the Dockerfile and run it on any container host or platform. Supply settings as environment variables from the host or platform. Keep real values out of the repository.

Copy `.env.example` and fill it in. Every variable is required except `PORT`, which defaults to `8080`. `JWT_SECRET_KEY` needs at least 32 random bytes.

```bash
docker build -t recallify-backend .
docker run -d --restart unless-stopped --stop-timeout 30 \
  -p 127.0.0.1:8080:8080 --env-file /secure/path/recallify.env recallify-backend
```

Production uses an external PostgreSQL database with SSL required. Prepare the schema before starting: Hibernate validates it without creating or changing tables. The app shuts down gracefully within 20 seconds. Put an HTTPS reverse proxy in front of the container, or use the platform's own HTTPS.

## Build

```bash
./mvnw clean package
```

## Tests And Coverage

From `backend/`, run `make test` for the unit and integration test suite. Run `make unit-test-coverage` to run the suite and print instruction, branch, and line coverage. JaCoCo writes the HTML report to `target/site/jacoco/index.html`.

## GitHub CI

`.github/workflows/backend-ci.yml` at the repository root runs on pushes and pull requests affecting the backend, and can also be started manually. It runs unit and integration tests and packages the app with Java 25, scans runtime dependencies with OSV-Scanner, validates both Compose files using dummy credentials, and builds the shared Docker image. It requires no GitHub secrets and does not publish or deploy the image.

## Pre-commit

From the repository root, install the local Git hook once per clone:

```bash
pipx install pre-commit
pre-commit install
```

The pinned hooks check trailing whitespace, final newlines, YAML syntax, merge markers, and staged secrets with Gitleaks. The first run downloads the hook environments (including Go for Gitleaks if needed). Whitespace hooks fix files automatically; review and stage those fixes before committing again.

Run `pre-commit run --all-files` for formatting and syntax checks across tracked files. Gitleaks always scans staged changes, so stage files before checking secrets. Maven tests and Docker builds stay in GitHub CI.

## Authentication

Most routes require:

```http
Authorization: Bearer <accessToken>
```

Public routes:

- `POST /api/user/register`
- `POST /api/user/login`
- `POST /api/user/sendResetCode`
- `POST /api/user/verifyResetCode`
- `PUT /api/user/resetPassword`
- `POST /api/user/refresh`

The API issues signed JWTs with distinct `token_type` claims: access tokens expire after 15 minutes, and refresh tokens after 7 days. Protected routes accept access tokens only. `POST /api/user/refresh` accepts a refresh token only and checks it against the stored token; logout invalidates that stored refresh token. Tokens issued before token-type validation was added are rejected, so users must log in again after upgrading.

Google sign-in also needs the same Google OAuth web client ID in `GOOGLE_CLIENT_ID` on the backend and `VITE_GOOGLE_CLIENT_ID` on the frontend. Add the frontend's deployed origin and `http://localhost:5173` to the OAuth client's authorized JavaScript origins. Only verified Gmail and Google Workspace accounts are accepted for safe account linking.

Signup, password reset, and profile password changes require at least 10 non-space characters, including one uppercase letter and one number. The backend enforces this rule.

Allowed CORS origins:

- `http://localhost:5173`
- `https://recallify-fe.vercel.app`

## API Reference

### User

| Method | Route                       | Description                             |
| ------ | --------------------------- | --------------------------------------- |
| `POST` | `/api/user/register`        | Create user and return tokens           |
| `POST` | `/api/user/login`           | Authenticate and return tokens          |
| `PUT`  | `/api/user/edit`            | Update profile and return new tokens    |
| `POST` | `/api/user/sendResetCode`   | Email password reset code               |
| `POST` | `/api/user/verifyResetCode` | Validate reset code                     |
| `PUT`  | `/api/user/resetPassword`   | Set a new password                      |
| `POST` | `/api/user/refresh`         | Exchange refresh token for access token |
| `POST` | `/api/user/logout`          | Invalidate refresh token                |

### Folders

| Method   | Route                           | Description                     |
| -------- | ------------------------------- | ------------------------------- |
| `POST`   | `/api/folder/create`            | Create a folder                 |
| `GET`    | `/api/folder/my`                | List the current user's folders |
| `POST`   | `/api/folder/edit`              | Rename or change visibility     |
| `DELETE` | `/api/folder/delete/{folderId}` | Delete a folder                 |
| `POST`   | `/api/folder/moveSet`           | Move a set into a folder        |
| `GET`    | `/api/folder/{folderId}/sets`   | List sets in a folder           |

### Sets

| Method   | Route                         | Description                           |
| -------- | ----------------------------- | ------------------------------------- |
| `POST`   | `/api/set/create`             | Create a set in an owned folder       |
| `GET`    | `/api/set/my`                 | List the current user's sets          |
| `GET`    | `/api/set/public`             | List public sets                      |
| `GET`    | `/api/set/meta/{setId}`       | Get set metadata                      |
| `POST`   | `/api/set/edit`               | Update title, visibility, and content |
| `POST`   | `/api/set/copy/{sourceSetId}` | Copy a set into an owned folder       |
| `DELETE` | `/api/set/delete/{setId}`     | Delete a set                          |

`create` and `copy` require `folderId` in the request body.

### MCQs

| Method | Route                         | Description                        |
| ------ | ----------------------------- | ---------------------------------- |
| `POST` | `/api/mcq/generate-from-pdf`  | Generate MCQs from an uploaded PDF |
| `GET`  | `/api/mcq/get/{setId}`        | Get MCQs for a set                 |
| `POST` | `/api/mcq/SRS/update/{mcqId}` | Update MCQ SRS data                |

`generate-from-pdf` expects multipart form data:

- `setId`
- `count`
- `level`
- `file`

### Flashcards

| Method | Route                                     | Description                              |
| ------ | ----------------------------------------- | ---------------------------------------- |
| `POST` | `/api/flashcard/generate-from-pdf`        | Generate flashcards from an uploaded PDF |
| `GET`  | `/api/flashcard/get/{setId}`              | Get flashcards for a set                 |
| `POST` | `/api/flashcard/SRS/update/{flashcardId}` | Update flashcard SRS data                |

`generate-from-pdf` expects multipart form data:

- `setId`
- `count`
- `level`
- `file`

### Scores

| Method | Route                    | Description                 |
| ------ | ------------------------ | --------------------------- |
| `POST` | `/api/score/store`       | Store an MCQ score          |
| `GET`  | `/api/score/get/{setId}` | Get score history for a set |

### Generation Utilities

| Method | Route                    | Description                   |
| ------ | ------------------------ | ----------------------------- |
| `POST` | `/api/upload/pdf`        | Extract text from a PDF       |
| `POST` | `/ai/generateMcqs`       | Generate MCQs from text       |
| `POST` | `/ai/generateFlashcards` | Generate flashcards from text |

These routes are authenticated. The frontend uses the PDF generation routes under `/api/mcq` and `/api/flashcard`.

## Current Frontend Contract

- Dashboard uses `/api/folder/my` and `/api/folder/create`.
- Folder detail uses `/api/folder/{folderId}/sets`.
- Public library currently calls `/api/folder/public`; that endpoint is not implemented in this backend.

## Generation Flow

```mermaid
sequenceDiagram
    participant Client
    participant API
    participant PDF as PDFBox
    participant Gemini
    participant DB as PostgreSQL

    Client->>API: Create set
    API-->>Client: setId
    Client->>API: Upload PDF with setId, count, level
    API->>PDF: Extract text
    PDF-->>API: Text
    API->>Gemini: Request generated content
    Gemini-->>API: MCQs or flashcards
    API->>DB: Save generated content and SRS rows
    API-->>Client: setId
```

## Troubleshooting

- `401 Unauthorized`: log in again or refresh the access token with `/api/user/refresh`.
- CORS failure: confirm the frontend origin is listed in `SecurityConfig`.
- Database connection failure: check `docker compose logs db`. Outside Compose, confirm `DB_*` values and that the database accepts SSL connections.
- Empty generation result: confirm `GEMINI_API_KEY`, PDF text extraction, and generation limits in `application.yml`.
